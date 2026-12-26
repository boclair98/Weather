'use strict';

const {site,assert,openPage,ready,find,launch,assertWidth} = require('./browser-helpers.cjs');
const date = offset => new Date(Date.now() + (9 + 24*offset)*3600000).toISOString().slice(0,10);
const when = (day,time) => new Date(date(day)+'T'+time+'+09:00');

async function warnings(browser) {
    const {page,context,errors} = await openPage(browser,390);
    const calls = [];
    let changed = false;
    let unavailable = false;
    let release;
    const gate = new Promise(resolve=>{release=resolve;});
    try {
        await page.clock.install({time:when(0,'09:30:00')});
        await context.route('**/*', async route=>{
            const url = new URL(route.request().url());
            if (url.origin !== site) return route.abort();
            if (!url.pathname.startsWith('/api/weather/')) return route.continue();
            const source = url.pathname.split('/').pop();
            calls.push(source);
            if (source==='warnings' && unavailable) {
                return route.fulfill({status:200,json:{status:'UNAVAILABLE',region:'서울 강남구',alerts:[]}});
            }
            if (source==='warnings' && changed) {
                await gate;
                return route.fulfill({status:200,json:{status:'ACTIVE',region:'서울 강남구',
                    referenceAt:when(0,'09:33:00').toISOString(),
                    alerts:[{title:'강풍주의보',area:'서울동남권',confirmed:true,appliesFrom:when(0,'09:33:00').toISOString()}]}});
            }
            return route.continue();
        });
        await page.goto(site);
        await (await find(page,'서울 강남구')).click();
        await ready(page);
        await page.click('.day-tab[data-day-offset="2"]');
        await ready(page);
        await page.waitForFunction(()=>document.querySelector('#goOutWindowTime').textContent.includes('모레'));
        calls.length = 0;
        await page.clock.fastForward(125000);
        await page.waitForFunction(()=>document.querySelector('#warningBanner').getAttribute('aria-busy')==='false');
        assert.deepEqual(calls,['warnings']);
        unavailable = true;
        await page.clock.fastForward(125000);
        await page.waitForFunction(()=>document.querySelector('#warningBanner').dataset.status==='UNAVAILABLE');
        await page.click('.secondary-insights summary');
        assert.equal(await page.textContent('#outingScoreLabel'),'추천 보류');
        assert.match(await page.textContent('#actionOutdoor'),/특보.*확인/);
        assert.doesNotMatch(await page.textContent('#outingScore'),/\d/);
        await page.click('.secondary-insights summary');
        unavailable = false;
        changed = true;
        calls.length = 0;
        const request = page.waitForRequest(r=>r.url().includes('/api/weather/warnings'));
        await page.clock.fastForward(125000);
        await request;
        assert.equal(await page.textContent('#goOutWindowTime'),'확인 중');
        release();
        await page.waitForFunction(()=>document.querySelector('#goOutWindowTime').textContent==='추천 보류');
        await page.waitForFunction(()=>document.querySelector('#goOutWindowReason').textContent.includes('기상특보가 바뀌'));
        assert.deepEqual(calls,['warnings','daily']);
        assert.match(await page.textContent('#warningBanner'),/강풍주의보/);
        assert.equal(await page.getAttribute('.day-tab[aria-pressed="true"]','data-day-offset'),'2');
        assert.equal(await page.textContent('#outingScoreLabel'),'추천 보류');
        assert.match(await page.textContent('#actionOutdoor'),/특보.*확인/);
        await assertWidth(page,'new alert');
        assert.deepEqual(errors,[]);
        console.log('PASS continuously visible future tab, isolated warning poll, held recommendation on conflict');
    } finally {
        release();
        await context.close();
    }
}

async function rollover(browser,late) {
    const {page,context,errors} = await openPage(browser,390);
    let release;
    const gate = new Promise(resolve=>{release=resolve;});
    let done;
    const returned = new Promise(resolve=>{done=resolve;});
    try {
        await page.clock.install({time:when(0,'23:48:00')});
        await context.route('**/*',async route=>{
            const url = new URL(route.request().url());
            if (url.origin !== site) return route.abort();
            if (late && url.pathname==='/api/routes/briefing') {
                try {
                    const response=await route.fetch();
                    await gate;
                    await route.fulfill({response});
                } catch {
                    // Cancellation can close the interception before the old result arrives.
                } finally {done();}
                return;
            }
            return route.continue();
        });
        await page.goto(site);
        await (await find(page,'대전 유성구')).click();
        await page.waitForSelector('#warningBanner[data-status="ACTIVE"]');
        await page.click('.advanced-tools summary');
        await page.fill('#routeDate',date(0));
        await page.fill('#routeTime','23:50');
        await page.fill('#routeOrigin','대전 유성구');
        await page.fill('#routeDestination','서울 강남구');
        await page.fill('#routeDuration','60');
        const request = page.waitForRequest(r=>r.url().includes('/api/routes/briefing'));
        await page.click('#loadRouteBriefing');
        await request;
        if(!late) await page.waitForSelector('#routeResult');
        await page.clock.fastForward(13*60000);
        await page.waitForFunction(expected=>document.querySelector('#routeDate').value===expected,date(1));
        release();
        if(late) await returned;
        await page.waitForFunction(()=>!document.querySelector('#loadRouteBriefing').disabled);
        assert.equal(await page.inputValue('#routeTime'),'02:00');
        assert.equal(await page.isVisible('#routeResult'),false);
        assert.equal(await page.isVisible('#routeError'),false);
        assert.deepEqual(errors,[]);
        console.log('PASS KST rollover clears '+(late?'pending':'completed')+' prior-day route');
    } finally {
        release();
        await context.close();
    }
}

launch(async browser=>{
    await warnings(browser);
    await rollover(browser,false);
    await rollover(browser,true);
}).catch(e=>{console.error(e.message.slice(0,420),e.stack.split('\n').find(line=>line.includes('turnover.cjs:')));process.exitCode=1;});
