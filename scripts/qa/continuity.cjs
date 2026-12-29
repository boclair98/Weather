'use strict';

// Only synthetic responses, identities and the isolated Spring fixture on loopback.
const {site,assert,capture,assertWidth,openPage,launch,ready,find} = require('./browser-helpers.cjs');
const date = day => new Date(Date.now() + (9 + day * 24) * 3600000).toISOString().slice(0,10).replaceAll('-','');
async function recover(browser,width) {
    const {page,context,errors} = await openPage(browser,width);
    const failed = new Set(['current','daily','hourly','warnings']);
    const calls = [];
    await context.route('**/*',async route=>{
        const url=new URL(route.request().url());
        if (url.origin !== site && url.origin !== 'https://cdn.jsdelivr.net') return route.abort();
        if (url.pathname.startsWith('/api/weather/')) {
            const name = url.pathname.split('/').pop();
            calls.push(name);
            if(failed.has(name)) return route.fulfill({status:503,json:{message:'조회 실패'}});
        }
        return route.continue();
    });
    const take = (...expected) => assert.deepEqual(calls.splice(0).sort(),expected.sort());
    try {
        await page.goto(site);
        await (await find(page,'대전 유성구')).click();
        await page.waitForSelector('#forecastRecovery');
        await page.waitForSelector('#warningBanner[data-status="UNAVAILABLE"]');
        assert.equal(await page.locator('#mainContent .retry-source:visible').count(),0);
        assert.equal(await page.locator('#stylePreview').isVisible(),false);
        assert.equal(await page.locator('#heroWeatherTemperature').isVisible(),false);
        assert.match(await page.innerText('#recoveryMessage'),/관측과 예보/);
        await assertWidth(page,'outage');
        await capture(page,'outage-'+width);
        take('current','daily','hourly','warnings');
        failed.clear();
        failed.add('daily');
        await page.press('#retryForecast','Enter');
        await page.waitForSelector('#retryDaily');
        await page.waitForSelector('#warningBanner[data-status="ACTIVE"]');
        await ready(page);
        await page.waitForFunction(()=>!document.querySelector('#retryForecast').disabled);
        take('current','daily','hourly','warnings');
        assert.equal(await page.isVisible('#forecastRecovery'),false);
        assert.equal(await page.isVisible('#stylePreview'),false);
        assert.equal(await page.isVisible('#hourlyTrack'),true);
        assert.equal(await page.evaluate(()=>document.activeElement.id),'heroWeatherCard');
        failed.clear();
        await page.press('#retryDaily','Enter');
        await page.waitForSelector('#stylePreview');
        await page.waitForFunction(()=>document.activeElement.id==='heroWeatherLocation');
        take('daily');
        await page.evaluate(()=>window.scrollTo({top:0,behavior:'instant'}));
        await page.evaluate(()=>document.fonts.ready);
        await capture(page,'restored-'+width);
        const m = await page.evaluate(()=>{
            const bottom = selector=>Math.round(document.querySelector(selector).getBoundingClientRect().bottom);
            const nav = document.querySelector('#mobileWeatherNav').getBoundingClientRect();
            return {temperature:bottom('.hourly-item strong'),packing:bottom('.weather-needs'),
                    available:nav.height ? Math.round(nav.top) : innerHeight};
        });
        console.log(width,m);
        if(width>=360) assert.ok(m.temperature<=m.available,JSON.stringify(m));
        if(width<=430) assert.ok(m.packing<=m.available);
        failed.add('planner');
        await page.click('.advanced-tools > summary');
        await page.waitForSelector('#retryPlanner');
        failed.clear();
        await page.press('#retryPlanner','Enter');
        await page.waitForSelector('#plannerDays .planner-day:nth-child(3)');
        take('planner','planner');
        assert.equal(await page.innerText('#plannerRecommendation'),'추천 시간 없음');
        assert.equal(await page.isVisible('#retryPlanner'),false);
        await assertWidth(page,'recovered');
        assert.deepEqual(errors,[]);
    } finally {await context.close();}
}
async function links(browser) {
    const {page,context,errors} = await openPage(browser);
    let authenticated = false;
    let leaked = false;
    await context.route('**/*',route=>{
        const request = route.request(),url = new URL(request.url());
        if(url.origin!==site || request.method()!=='GET') return route.abort();
        if(url.pathname==='/' && url.searchParams.has('location')) leaked=true;
        return authenticated ? route.continue({headers:{...request.headers(),'x-coders-user':'qa-link-test'}}) : route.continue();
    });
    try {
        const mail = day => site+'/#forecast?'+new URLSearchParams({location:'대전 유성구',nx:67,ny:101,date:date(day),hour:'21'});
        await page.goto(mail(1));
        await ready(page);
        await page.waitForFunction(()=>document.activeElement.dataset.time==='21:00');
        assert.equal(await page.getAttribute('.day-tab[aria-pressed="true"]','data-day-offset'),'1');
        assert.ok(!await page.locator('#hourDetailDialog').isVisible());
        await capture(page,'mail-hour');
        await page.goto(site+'/?again');
        await page.goto(mail(-1));
        await page.waitForSelector('#weatherActionStatus:visible');
        assert.match(await page.textContent('#weatherActionStatus'),/오늘/);
        assert.equal(await page.getAttribute('.day-tab[aria-pressed="true"]','data-day-offset'),'0');
        await page.goto(site+'/?again#manage-subscription');
        await page.waitForSelector('#manageLogin[open]');
        await assertWidth(page,'manage login');
        await capture(page,'manage-login');
        await page.locator('#manageLoginAction').evaluate((a,href)=>a.href=href,site+'/?back');
        authenticated = true;
        await page.click('#manageLoginAction');
        await page.waitForSelector('.manager-drawer[open] #managerSummary');
        await page.waitForFunction(()=>document.querySelector('#managerSummary').textContent.includes('등록된 구독이 없어요'));
        assert.equal(await page.evaluate(()=>sessionStorage.getItem('weather.manage.return')),null);
        assert.ok(!leaked);
        assert.deepEqual(errors,[]);
    } finally {await context.close();}
}
launch(async browser=>{
    await links(browser);
    for(const width of [390,360,320,1440]) await recover(browser,width);
    console.log('PASS letter links, sign-in intent, outages, keyboard retry, isolated planner and visible temperatures');
}).catch(error=>{console.error(error.stack.slice(0,750));process.exitCode=1;});
