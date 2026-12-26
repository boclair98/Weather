'use strict';

// Fresh guest contexts, unthrottled Chromium. No sign-in, provider keys, location permission,
// account writes, history or persistent browser profile. Optional --production performs only GETs.
const fs = require('node:fs');
const path = require('node:path');
const {site,assert,launch,openPage,capture} = require('./browser-helpers.cjs');
const live = process.argv.includes('--production');
const before = process.argv.includes('--before');
const origin = live ? 'https://weather.coders.kr' : site;
const label = (before?'before-':'after-')+(live?'live':'fixture');
const results = [];
const queries = ['대전 유성구','대전 유성구','대전 유성구'];

async function measure(browser, index) {
    const {context,page,errors} = await openPage(browser,390);
    const responses = [], failed = [], pending = new Set();
    page.on('request',req=>pending.add(new URL(req.url()).pathname));
    for (const event of ['requestfinished','requestfailed']) page.on(event,req=>pending.delete(new URL(req.url()).pathname));
    await context.route('**/*',route=>{
        const req = route.request();
        const url = new URL(req.url());
        if(req.method()!=='GET' || ![origin,'https://cdn.jsdelivr.net'].includes(url.origin) ||
            /^\/api\/(users|admin|auth)/.test(url.pathname)) return route.abort();
        return route.continue();
    });
    const cdp = await context.newCDPSession(page);
    await cdp.send('DOM.enable');
    await cdp.send('CSS.enable');
    page.on('response',r=>{
        const {pathname} = new URL(r.url());
        if(pathname.startsWith('/api/')) responses.push([pathname,r.status()]);
    });
    page.on('requestfailed',req=>{if(req.failure()?.errorText!=='net::ERR_ABORTED')failed.push(new URL(req.url()).pathname);});
    await page.addInitScript(()=>{
        const elapsed = start => Math.round(performance.now() - start);
        const stats = window.stats = {paint:0, shift:0};
        new PerformanceObserver(list=>{for (const e of list.getEntries()) stats.paint=Math.round(e.startTime);})
            .observe({type:'largest-contentful-paint',buffered:true});
        new PerformanceObserver(list=>{for (const e of list.getEntries()) if(!e.hadRecentInput) stats.shift+=e.value;})
            .observe({type:'layout-shift',buffered:true});
        addEventListener('click',event=>{
            if (event.target.closest('#searchLocation')) stats.searchAt=performance.now();
            if (event.target.closest('#locationResults button')) stats.chooseAt=performance.now();
        },true);
        new MutationObserver(()=>{
            const text = id => document.getElementById(id)?.textContent?.trim() || '';
            if(stats.searchAt&&!('searchMs' in stats)&&document.querySelector('#locationResults button')) stats.searchMs=elapsed(stats.searchAt);
            if(!stats.chooseAt) return;
            if(!('currentMs' in stats) && /관측/.test(text('heroWeatherStatus')) &&
                /\d/.test(text('heroWeatherTemperature'))) stats.currentMs=elapsed(stats.chooseAt);
            if(!('hourlyMs' in stats) && document.querySelector('#hourlyTrack button')) stats.hourlyMs=elapsed(stats.chooseAt);
            if(!('allMs' in stats) && 'currentMs' in stats && 'hourlyMs' in stats &&
                document.querySelector('#weatherPreview[aria-busy="false"]')) stats.allMs=elapsed(stats.chooseAt);
            if(!('essentialsMs' in stats) && 'currentMs' in stats && /\d\d:\d\d|예보 없음|시각 미확인|관측 중/.test(text('nextPrecipitation')) &&
                text('heroOuter') && !/확인 중|부족/.test(text('heroOuter')) &&
                document.querySelector('#warningBanner[data-status]:not([data-status="loading"])')) {
                stats.essentialsMs=elapsed(stats.chooseAt);
            }
        }).observe(document,{attributes:true,childList:true,subtree:true});
    });
    const response = await page.goto(origin, {waitUntil:'commit',timeout:45000});
    console.log(label,index,'HTTP',response.status());
    await page.waitForLoadState('domcontentloaded',{timeout:45000}).catch(()=> {
        console.log('DOM not ready within 45s',Array.from(pending).slice(0,8));
    });
    await page.waitForLoadState('load',{timeout:15000}).catch(()=> {
        console.log('Late requests',Array.from(pending).slice(0,8));
    });
    assert.equal(response.status(),200);
    await page.evaluate(()=>Promise.race([document.fonts.ready,new Promise(resolve=>setTimeout(resolve,4000))]));
    await page.waitForTimeout(220);
    const initial = await page.evaluate(()=>{
        const nav=performance.getEntriesByType('navigation')[0];
        return {FCP:performance.getEntriesByName('first-contentful-paint')[0]?.startTime,
            preInputLCP:window.stats.paint,TTFB:Math.round(nav.responseStart),htmlTransfer:nav.transferSize,
            load:Math.round(nav.loadEventEnd),initialCLS:+window.stats.shift.toFixed(4),
            searchY:Math.round(document.querySelector('#locationQuery').getBoundingClientRect().top)};
    });
    if(index===0) await capture(page,label+'-initial');
    await page.fill('#locationQuery',queries[index]);
    await page.click('#searchLocation');
    const first = page.locator('#locationResults button').first();
    await first.waitFor({timeout:20000});
    const exact = /행정구역/.test(await first.innerText());
    if(index===0) await capture(page,label+'-search');
    await first.click();
    await page.waitForFunction(()=>window.stats.hourlyMs!=null && window.stats.currentMs!=null &&
        (!document.getElementById('heroOuter') || window.stats.essentialsMs!=null),null,{timeout:25000}).catch(()=>{});
    await page.waitForTimeout(400);
    await page.evaluate(()=>Promise.race([document.fonts.ready,new Promise(resolve=>setTimeout(resolve,4000))]));
    if(index===0) await capture(page,label+'-forecast');
    const readout = await page.evaluate(()=>{
        const metrics = window.stats;
        const times = ['searchMs','currentMs','hourlyMs','essentialsMs','allMs'].map(name=>[name,metrics[name]??null]);
        const observation = document.querySelector('#heroWeatherStatus')?.innerText;
        return {...Object.fromEntries(times), observation, warning:document.querySelector('#warningBanner')?.dataset.status || null,
            hourlyY: Math.round(document.querySelector('#hourlyTrack').getBoundingClientRect().top),
            bytes:performance.getEntriesByType('resource').reduce((sum,r)=>sum+r.transferSize,0),
            api:performance.getEntriesByType('resource').filter(r=>r.name.includes('/api/')).map(r=>[new URL(r.name).pathname,Math.round(r.duration),r.transferSize])};
    });
    const dom = await cdp.send('DOM.getDocument');
    const {nodeId}=await cdp.send('DOM.querySelector',{nodeId:dom.root.nodeId,selector:'#heroWeatherLocation'});
    const fonts=(await cdp.send('CSS.getPlatformFontsForNode',{nodeId})).fonts.map(f=>[f.familyName,f.glyphCount]);
    const row = {index, label, browser:browser.version(),encoding:response.headers()['content-encoding']||'identity',
        ...initial,exact,...readout,fonts,responses,failed,jsErrors:errors.length};
    console.log(JSON.stringify(row));
    results.push(row);
    if(process.env.WEATHER_QA_OUT) fs.writeFileSync(path.join(process.env.WEATHER_QA_OUT,label+'-metrics.json'),JSON.stringify(results,null,2));
    await context.close();
}
launch(async browser=>{
    for(let i=0; i<queries.length; i++) await measure(browser,i);
}).catch(e=>{console.error(e.stack.split('\n').slice(0,3).join('\n'));process.exitCode=1;});
