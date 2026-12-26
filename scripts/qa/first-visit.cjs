'use strict';

// Run separately, on a newly started loopback app. No production target.
const {assert,site,provider,launch,openPage,find,ready,assertWidth,capture} = require('./browser-helpers.cjs');
const {setTimeout: wait} = require('node:timers/promises');
const inspection = async () => (await fetch(provider+'/inspection',{redirect:'error'})).json();
const phase = query => fetch(provider+'/scenario?'+query,{method:'POST',redirect:'error'});

const packingPosition=page=>page.evaluate(()=>{
    const bottom=selector=>Math.round(document.querySelector(selector).getBoundingClientRect().bottom);
    const nav=document.getElementById('mobileWeatherNav').getBoundingClientRect();
    return {packing:bottom('#heroEssentials'),limit:nav.height?nav.top:innerHeight};
});

async function districtAlert(browser, width, confirmedTimes) {
    const {context,page,errors}=await openPage(browser,width);
    const query=confirmedTimes?'경기 과천시':'서울 강남구';
    await page.goto(site);
    await page.evaluate(()=>document.fonts.ready);
    if(confirmedTimes) {
        // One unambiguous address should be selected directly.
        await page.fill('#locationQuery',query);
        await page.click('#searchLocation');
    } else {
        await (await find(page,query)).click();
    }
    await ready(page);
    await page.evaluate(()=>window.scrollTo({top:0,behavior:'instant'}));
    const banner=page.locator('#warningBanner');
    assert.equal(await banner.getAttribute('data-status'),'ACTIVE');
    const text=await banner.innerText();
    assert.ok(text.includes(query),text);
    assert.match(text,/한파주의보 발효 중/);
    assert.doesNotMatch(text,/양평서부/);
    if(confirmedTimes) {
        assert.match(text,/발표 \d+\/\d+ 11:00/);
        assert.match(text,/발효 \d+\/\d+ 21:00/);
        assert.equal(await banner.locator('time').count(),2);
    } else {
        assert.match(text,/발표·발효 미확인/);
        assert.match(text,/현황 발표 \d+\/\d+ 21:00/);
        assert.doesNotMatch(text,/발효 \d+\/\d+/);
    }
    await assertWidth(page,'single warning');
    const position=await packingPosition(page);
    await capture(page,'decimal-'+(confirmedTimes?'zone':'missing')+'-'+width);
    console.log(query,width,position);
    assert.ok(position.packing<=position.limit, JSON.stringify(position));
    const summary=banner.locator('summary');
    await summary.focus();
    await page.keyboard.press('Enter');
    await banner.locator('details[open]').waitFor();
    if(confirmedTimes) assert.match(await banner.innerText(),/경기도\(과천,.*양평서부\)/s);
    assert.match(await banner.innerText(),/특보 현황.*통보문 발표.*조회/s);
    await assertWidth(page,'open full warning district list');
    await page.keyboard.press('Space');
    await banner.locator('details[open]').waitFor({state:'detached'});
    await page.click('#previewBriefing');
    const letter=page.locator('#briefingPreviewDialog[open][aria-busy="false"]');
    await letter.waitFor();
    const official=letter.locator('.letter-official');
    assert.equal(await official.getAttribute('href'),'https://www.weather.go.kr/w/special-report/overall.do');
    assert.ok(await official.isVisible() && (await official.boundingBox()).height>=44);
    const lead=await letter.locator('#previewSafety').innerText();
    assert.match(lead,/한파주의보.*두꺼운 패딩/s);
    assert.doesNotMatch(lead,/양평서부/);
    if (confirmedTimes) assert.match(lead,/과천시 · 발표 .*11:00 KST · 발효 .*21:00 KST/s);
    else assert.match(lead,/발표·발효 미확인/);
    await capture(page, 'decimal-mail-lead-' + width + (confirmedTimes ? '' : '-unknown'));
    await letter.locator('.letter-preview-details summary').click();
    await page.waitForSelector('#briefingPreviewStyle',{state:'visible'});
    const body=await letter.innerText();
    assert.match(body,/한파주의보/);
    if(confirmedTimes) assert.match(body,/과천시 · 발표 .*11:00 KST · 발효 .*21:00 KST.*양평서부/s);
    else assert.match(body,/발표·발효 미확인 · 현황 발표 .*21:00 KST/);
    await assertWidth(page,'warning preview');
    await page.keyboard.press('Escape');
    await page.click('.weather-display-options summary');
    await page.click('#themeToggle');
    await page.waitForSelector('body[data-theme="dark"]');
    await page.evaluate(()=>window.scrollTo({top:0,behavior:'instant'}));
    await assertWidth(page,'dark warning');
    await capture(page,'decimal-'+(confirmedTimes?'zone':'missing')+'-dark-'+width);
    assert.deepEqual(errors,[]);
    await context.close();
}

async function measure(browser) {
    const delay = 4200;
    assert.ok((await phase('mode=decimal&reset=1&slow=getWthrWrnMsg&delay='+delay)).ok);
    const start=performance.now();
    const home=await fetch(site+'/',{redirect:'error'});
    assert.equal(home.status,200);
    await home.text();
    const htmlMs=Math.round(performance.now()-start);
    for(let i=0;i<40 && !(await inspection()).attempts.getWthrWrnMsg;i++) await wait(50);
    const during = await inspection();
    assert.equal(during.attempts.getWthrWrnMsg,1);
    assert.ok(!during.completed.getWthrWrnMsg, 'Home waited on the national report');
    assert.deepEqual(Object.keys(during.attempts),['getWthrWrnMsg']);
    console.log('First HTML',htmlMs,'ms, no geolocation or selected region, national report still in flight.');
    const extra=await Promise.all(Array.from({length:3},()=>fetch(site+'/',{redirect:'error'})));
    for(const response of extra) {assert.equal(response.status,200); await response.text();}
    const readStart=performance.now();
    const url = site+'/api/weather/warnings?locationName='+encodeURIComponent('대전 유성구');
    const reports=await Promise.all([1,2].map(async()=> (await fetch(url,{redirect:'error'})).json()));
    assert.deepEqual(reports.map(r=>r.status),['NONE','NONE']);
    const after = await inspection();
    assert.equal(after.attempts.getWthrWrnMsg,1);
    assert.equal(after.completed.getWthrWrnMsg,1);
    console.log('Four home loads, two regional reads and one',delay,'ms upstream call. Regional wait',Math.round(performance.now()-readStart),'ms.');
    // Complete and cache the one slow source before measuring the visible region.
    await phase('mode=decimal');
    for (const width of [320,360,390,1440]) {
        const {context,page,errors}=await openPage(browser,width);
        await page.goto(site);
        await page.evaluate(()=>document.fonts.ready);
        const first=await find(page,'대전 유성구');
        const selection=performance.now();
        await first.click();
        await ready(page);
        const spent=Math.round(performance.now()-selection);
        assert.equal(await page.getAttribute('#warningBanner','data-status'),'NONE');
        assert.match(await page.locator('#heroWeatherTemperature').innerText(),/-10\.5/);
        assert.match(await page.locator('#nextPrecipitation').innerText(),/예보 없음/);
        if (new Date(Date.now()+9*3600000).getUTCHours()>=6) {
            assert.match(await page.locator('#rangeSource').innerText(),/최저/);
        }
        await page.evaluate(()=>window.scrollTo({top:0,behavior:'instant'}));
        await assertWidth(page,width+' no alerts');
        const size=await packingPosition(page);
        await capture(page,'decimal-clear-'+width);
        assert.ok(size.packing<=size.limit, JSON.stringify(size));
        await page.click('#warningBanner summary');
        assert.match(await page.locator('#warningBanner details').innerText(),/유성구.*발표.*조회/s);
        await assertWidth(page,'open report source');
        await page.click('#warningBanner summary');
        await page.click('.weather-display-options summary');
        await page.click('#themeToggle');
        await page.waitForSelector('body[data-theme="dark"]');
        await page.evaluate(()=>window.scrollTo({top:0,behavior:'instant'}));
        await assertWidth(page,'dark with decimal');
        await capture(page,'decimal-dark-'+width);
        assert.deepEqual(errors,[]);
        console.log(width,spent,'ms',size);
        await context.close();
    }
    for(const width of [320,390,1440]) await districtAlert(browser,width,true);
    await districtAlert(browser,320,false);
    assert.equal((await inspection()).attempts.getWthrWrnMsg,1);
}
launch(measure).finally(()=>phase('')).then(()=>console.log('PASS asynchronous first visit and narrow numeric layout'))
    .catch(e=>{console.error(e.message.slice(0,200),e.stack.split('\n').find(s=>s.includes('first-visit.cjs:')));process.exitCode=1;});
