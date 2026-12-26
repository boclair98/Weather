'use strict';

// Local platform checks only. Do not open the native share sheet or install an OS application.
const {assert,site,capture,ready,find,assertWidth,openPage,launch} = require('./browser-helpers.cjs');
const path = require('node:path');
const kst = offset => new Date(Date.now()+(9+offset*24)*3600000).toISOString().slice(0,10);
let stage;
const log = name=>{stage=name;console.log(name);};
async function exercise(browser) {
    const {context,page,errors} = await openPage(browser,390,{serviceWorkers:'allow'});
    const click = selector=>page.click(selector);
    const settings = async ()=>{
        if (!await page.locator('.weather-display-options').evaluate(el=>el.open)) await click('.weather-display-options summary');
    };
    try {
        await context.route('https://**/*',r=>r.abort());
        await page.addInitScript(()=>{
            Object.defineProperty(navigator,'share',{configurable:true,value:async data=>{window.shared=data;}});
            window.print = ()=>{window.printRequested=true;};
        });
        log('Canonical, OpenGraph, Twitter and app metadata');
        const response = await page.goto(site);
        assert.ok(response.ok());
        assert.match(response.headers()['cache-control'],/no-store/);
        assert.equal(response.headers()['referrer-policy'],'no-referrer');
        const prop = name=>page.getAttribute('meta[property="'+name+'"]','content');
        const canonical = await page.getAttribute('link[rel="canonical"]','href');
        assert.equal(canonical,'https://weather.coders.kr/');
        assert.equal(await prop('og:url'),canonical);
        assert.match(await prop('og:title'),/날씨한편/);
        assert.equal(await prop('og:image'),canonical+'weather-share.png');
        assert.equal(await page.getAttribute('meta[name="twitter:image"]','content'),await prop('og:image'));
        assert.equal(await page.getAttribute('meta[name="robots"]','content'),'index,follow');
        assert.ok(await page.getAttribute('meta[name="description"]','content'));
        assert.ok(await prop('og:image:alt'));
        const seo = await page.evaluate(async()=>{
            const sizes = async src=>{
                const image=new Image();
                image.src=src;
                await image.decode();
                return image.naturalWidth+'x'+image.naturalHeight;
            };
            const manifest = await (await fetch('/manifest.webmanifest')).json();
            const icons=await Promise.all(manifest.icons.map(async icon=>[icon.sizes,await sizes(icon.src),icon.purpose]));
            return {name:manifest.name,icons,preview:await sizes('/weather-share.png')};
        });
        assert.equal(seo.name,'날씨한편');
        assert.equal(seo.preview,'1200x630');
        assert.ok(seo.icons.every(([expected,actual])=>expected===actual) && seo.icons.some(a=>a[2]==='maskable'));
        const cdp = await context.newCDPSession(page);
        await cdp.send('Page.enable');
        await page.waitForFunction(()=>navigator.serviceWorker.controller!==null);
        const manifest = await cdp.send('Page.getAppManifest');
        assert.ok(manifest.url.endsWith('/manifest.webmanifest'));
        assert.deepEqual(manifest.errors.filter(e=>e.critical),[]);
        const install = await cdp.send('Page.getInstallabilityErrors');
        console.log('Installability',install.installabilityErrors.map(e=>e.errorId));
        assert.deepEqual(install.installabilityErrors,[]);
        log('Installation prompt button with a local event, never install');
        await (await find(page,'대전 유성구')).click();
        await ready(page);
        await page.evaluate(()=>{
            const event = new Event('beforeinstallprompt',{cancelable:true});
            event.prompt=async()=>{window.requestedInstall=true;return {outcome:'dismissed'};};
            window.dispatchEvent(event);
        });
        await settings();
        await click('#installFromSettings');
        assert.ok(await page.evaluate(()=>window.requestedInstall));
        assert.equal(await page.isVisible('#installFromSettings'),false);
        log('Shared forecast contains selected date, no precise coordinates or account data');
        await click('.day-tab[data-day-offset="1"]');
        await ready(page);
        await click('#shareWeather');
        const shared = await page.evaluate(()=>window.shared);
        assert.ok(shared.title.includes(kst(1)) && shared.title.includes('유성구'));
        assert.ok(shared.text.includes('18:00') && shared.text.includes('눈') && shared.text.includes('°C'));
        const link = new URL(shared.url);
        assert.equal(link.origin,site);
        assert.equal(link.searchParams.get('date'),kst(1));
        assert.deepEqual([...link.searchParams.keys()].sort(),['date','day','location','nx','ny','period','source']);
        await page.goto(shared.url);
        await ready(page);
        assert.equal(await page.getAttribute('.day-tab[aria-pressed="true"]','data-day-offset'),'1');
        assert.match(await page.innerText('#heroWeatherLocation'),/유성구/);
        link.searchParams.set('date',kst(-1));
        await page.goto(link.href);
        await ready(page);
        assert.equal(await page.getAttribute('.day-tab[aria-pressed="true"]','data-day-offset'),'0');
        assert.match(await page.innerText('#weatherActionStatus'),/오늘/);
        link.searchParams.delete('date');
        await page.goto(link.href);
        await ready(page);
        assert.equal(await page.getAttribute('.day-tab[aria-pressed="true"]','data-day-offset'),'1');
        await page.evaluate(()=>{
            delete navigator.share;
            Object.defineProperty(navigator,'clipboard',{configurable:true,value:{writeText:async t=>{window.copied=t;}}});
        });
        await click('#shareWeather');
        assert.ok(await page.evaluate(()=>window.copied.includes('source=share')));
        log('Print action, print media and PDF, no account or navigation controls');
        await settings();
        await click('#printWeather');
        assert.ok(await page.evaluate(()=>window.printRequested));
        await page.setViewportSize({width:794,height:1123});
        await page.emulateMedia({media:'print'});
        await page.evaluate(()=>{
            window.scrollTo({top:0,behavior:'instant'});
            window.dispatchEvent(new Event('beforeprint'));
        });
        assert.equal(await page.locator('#hourlyTrack .hourly-item').count(),24);
        assert.ok(await page.evaluate(()=>[...document.querySelectorAll('#hourlyTrack .hourly-item')].every(item=>
            item.clientWidth > 85 && item.clientWidth >= item.scrollWidth - 1 &&
            getComputedStyle(item.querySelector('.hourly-extra')).fontSize==='0px' &&
            getComputedStyle(item.querySelector('.hourly-extra'),'::after').fontSize==='12px' &&
            item.querySelector('.hourly-rain-probability').getBoundingClientRect().height < 36)), 'Print columns must fit Korean labels');
        await capture(page,'print',{fullPage:true});
        await page.evaluate(()=>window.dispatchEvent(new Event('afterprint')));
        assert.equal(await page.locator('#hourlyTrack .hourly-item').count(),12);
        for (const selector of ['.account-bar','.mobile-weather-nav','.manager-drawer','.subscribe-drawer','.weather-toolbar']) {
            assert.ok(!await page.isVisible(selector),selector);
        }
        assert.ok(await page.isVisible('#heroWeatherLocation'));
        assert.ok(await page.isVisible('#warningBanner'));
        assert.ok(await page.isVisible('#hourlyTrack .hourly-item'));
        await assertWidth(page,'print');
        const output = process.env.WEATHER_QA_OUT;
        const pdf = await page.pdf({format:'A4',printBackground:false,
            ...(output?{path:path.join(output,'weather-print.pdf')}:{})});
        assert.ok(pdf.toString('ascii',0,5)==='%PDF-');
        console.log('Print bytes',pdf.length,'pages',pdf.toString('latin1').match(/\/Type\s*\/Page\b/g)?.length);
        assert.equal(await page.locator('#hourlyTrack .hourly-item').count(),12);
        await page.emulateMedia({media:'screen'});
        await settings();
        await click('#themeToggle');
        await page.waitForSelector('body[data-theme="dark"]');
        await page.emulateMedia({media:'print'});
        const darkPaper = await page.evaluate(()=>[getComputedStyle(document.body).backgroundColor,
            getComputedStyle(document.querySelector('#heroWeatherLocation')).color]);
        assert.equal(darkPaper[0],'rgb(255, 255, 255)');
        assert.ok(darkPaper[1].includes('rgb(19, 37, 53)') || darkPaper[1].includes('rgb(20, 44, 66)'));
        await page.emulateMedia({media:'screen'});
        await page.setViewportSize({width:390,height:844});

        log('Offline shell and API errors, without caching a session or a shared link');
        const urls = await page.evaluate(async()=>{
            await fetch('/api/users/me',{cache:'no-store'});
            const lists = await Promise.all((await caches.keys()).map(async key=>(await (await caches.open(key)).keys()).map(r=>r.url)));
            return lists.flat().map(url=>new URL(url).pathname);
        });
        assert.ok(urls.includes('/offline.html') && urls.includes('/weather.css'));
        assert.ok(urls.every(s=>/^\/(offline\.html|weather[-.\w]+\.(?:js|css|png)|weather\.css|favicon\.svg|manifest\.webmanifest)$/.test(s)));
        await context.setOffline(true);
        await page.waitForSelector('#networkStatus');
        assert.equal(await page.evaluate(async()=>(await fetch('/api/weather/current',{cache:'no-store'})).status),503);
        const navigation = await page.reload({waitUntil:'domcontentloaded'});
        assert.ok(navigation.fromServiceWorker());
        await page.waitForSelector('.offline-page');
        assert.match(await page.innerText('body'),/인터넷 연결/);
        assert.doesNotMatch(await page.innerText('body'),/유성구|강남구|한파주의보/);
        await capture(page,'offline-390');
        await assertWidth(page,'offline');
        await context.setOffline(false);
        await click('.offline-retry');
        await ready(page);
        assert.deepEqual(errors,[]);
        console.log('PASS metadata, installability, share, print and offline');
    } catch(error) {
        await capture(page,'platform-failure');
        console.log('App errors',errors);
        throw error;
    } finally {
        await context.close();
    }
}
launch(exercise).catch(error=>{console.error(stage,error);process.exitCode=1;});
