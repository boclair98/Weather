'use strict';
const {site,assert,openPage,launch,capture,ready,assertWidth} = require('./browser-helpers.cjs');

const kst = offset => new Date(Date.now() + (9+24*offset)*3600000).toISOString().slice(0,10);
let step;
async function exercise(browser,width) {
    const {page,context,errors} = await openPage(browser,width);
    const check = label => { step = label; console.log(width,label); };
    const focus = selector => page.waitForFunction(s=>document.activeElement?.matches(s), selector);
    const screenshots = async (label,id) => {
        if(id) await page.locator(id).evaluate(el => el.scrollIntoView({block:'start'}));
        await assertWidth(page,label);
        await capture(page,label+'-'+width);
    };
    try {
        await context.route('**/*', route=>new URL(route.request().url()).origin === site?route.continue():route.abort());
        await page.goto(site);
        check('Long Korean address with selected forecast, preview and comparison');
        const daily = page.waitForRequest(r=>r.url().includes('/api/weather/daily'));
        await page.fill('#locationQuery','긴지역');
        await page.press('#locationQuery','Enter');
        const place = new URL((await daily).url()).searchParams.get('locationName');
        assert.ok(place.length<=200 && place.includes(' · 대전광역시 유성구'));
        await ready(page);
        assert.match(await page.innerText('#warningBanner'), /한파주의보/);
        await screenshots('long-place');
        await page.click('#previewBriefing');
        await page.waitForSelector('#briefingPreviewDialog[aria-busy="false"]');
        await screenshots('long-letter');
        await page.keyboard.press('Escape');
        await page.click('#compareWeather');
        await page.waitForSelector('#weatherCompareDialog[open]');
        await screenshots('long-compare');
        await page.keyboard.press('Escape');
        check('Reject implicit ambiguous place without changing the main forecast');
        await page.click('.advanced-tools summary');
        await page.fill('#routeOrigin','중앙역');
        await page.fill('#routeDestination','대전 유성구');
        await page.fill('#routeDate',kst(1));
        await page.fill('#routeTime','18:00');
        await page.fill('#routeDuration','60');
        await page.click('#loadRouteBriefing');
        await page.waitForSelector('#routeError:not([hidden])');
        assert.match(await page.innerText('#routeError'),/여러 곳/);
        await screenshots('route-ambiguous','#routePlanner');
        check('Choose the second location by keyboard, preserve the forecast and route date');
        await page.press('#routeOrigin','Enter');
        await focus('#locationQuery');
        await page.waitForSelector('#locationResults button:nth-child(2)');
        await screenshots('route-picker');
        await page.press('#locationQuery','ArrowDown');
        await page.keyboard.press('ArrowDown');
        await page.keyboard.press('Enter');
        await focus('#findOrigin');
        assert.match(await page.innerText('#routeOriginInfo'),/경기도 안산시/);
        assert.equal(await page.inputValue('#routeDate'),kst(1));
        assert.ok((await page.innerText('#routeDateNote')).includes(kst(0)));
        assert.ok((await page.innerText('#routeDateNote')).includes(kst(1)));
        await page.click('#findDestination');
        await focus('#locationQuery');
        await page.keyboard.press('Escape');
        await focus('#findDestination');
        assert.equal(await page.inputValue('#routeDestination'),'대전 유성구');
        const route = page.waitForResponse(r=>r.url().includes('/api/routes/briefing'));
        await page.click('#loadRouteBriefing');
        const selected = await route;
        assert.ok(new URL(selected.url()).searchParams.has('originChoice'));
        assert.equal((await selected.json()).origin.regionName,'경기도 안산시 단원구');
        await page.waitForSelector('#routeResult');
        await screenshots('route-chosen','#routePlanner');
        assert.match(await page.innerText('#heroWeatherLocation'),/연구단지/);
        check('Edited partial suggestion cannot reuse the previous choice');
        await page.fill('#routeOrigin','일부중앙역');
        assert.equal(await page.isVisible('#routeResult'),false);
        assert.equal((await page.innerText('#routeOriginInfo')).trim(),'');
        await page.click('#loadRouteBriefing');
        await page.waitForSelector('#routeError:not([hidden])');
        assert.match(await page.innerText('#routeError'),/일부/);
        await page.click('#findOrigin');
        await page.waitForSelector('#locationResults button:nth-child(2)');
        await page.locator('#locationResults button').first().click();
        await focus('#findOrigin');
        await page.click('#loadRouteBriefing');
        await page.waitForSelector('#routeResult');
        assert.match(await page.innerText('#routeOriginInfo'),/부산/);
        await assertWidth(page,'after choice');
        assert.deepEqual(errors,[]);
    } catch (e) {
        await capture(page,'failure-places-'+width);
        throw e;
    } finally {await context.close();}
}
async function stations(browser,width) {
    const {page,context,errors} = await openPage(browser,width);
    const choose = async index => {
        await page.fill('#locationQuery','중앙역');
        await page.click('#searchLocation');
        await page.locator('#locationResults button').nth(index).click();
    };
    try {
        step = 'Compare stations with the same name';
        await page.goto(site);
        await choose(0);
        await ready(page);
        await page.click('#compareWeather');
        await page.selectOption('#compareDay','1');
        await page.selectOption('#compareTime','18:00');
        await page.click('#compareFindPlace');
        await choose(1);
        await page.waitForSelector('#weatherCompareDialog[open]');
        assert.equal(await page.locator('#comparePlaceChoices input:checked').count(),2);
        await page.click('#runWeatherCompare');
        await page.waitForSelector('#compareSummary .compare-row:nth-child(2)');
        await capture(page,'compare-stations-'+width);
        for (const selector of ['#comparePlaceChoices','#compareSummary','#compareResults']) {
            const text = await page.textContent(selector);
            assert.match(text,/중앙역/);
            assert.match(text,/부산/);
            assert.match(text,/안산/);
        }
        await assertWidth(page,'two stations');
        assert.deepEqual(errors,[]);
        console.log(width,step,'passed');
    } finally {await context.close();}
}
async function regionalStation(browser,width) {
    const {page,context,errors} = await openPage(browser,width);
    const read = id => page.locator('#' + id).innerText();
    try {
        step = 'A station in a different district is only a regional reference';
        await page.goto(site);
        await page.fill('#locationQuery','서울 송파구');
        await page.click('#searchLocation');
        // A unique administrative match opens directly in the isolated geocoder.
        await ready(page);
        assert.match(await read('heroWeatherLocation'),/송파구/);
        assert.match(await read('airOverviewHeading'),/시·도 참고/);
        assert.match(await read('weatherAirStation'),/서울 강남구 측정소/);
        assert.match(await read('airObservationContext'),/현지 위험 판단에서 제외/);
        await page.locator('.air-overview').evaluate(el=>el.scrollIntoView({behavior:'instant',block:'center'}));
        await assertWidth(page,'reference station');
        await capture(page,'regional-air-'+width);
        await page.click('#previewBriefing');
        await page.waitForSelector('#briefingPreviewDialog[open][aria-busy="false"]');
        assert.match(await read('briefingPreviewAir'),/시·도 참고 관측/);
        await page.click('.letter-preview-details summary');
        const details = page.locator('#briefingPreviewStyle dd').filter({hasText:'서울 강남구 측정소'});
        await details.scrollIntoViewIfNeeded();
        assert.match(await details.innerText(),/현지 위험 판단에는 쓰지 않아요/);
        await assertWidth(page,'mail reference station');
        await capture(page,'regional-preview-'+width);
        assert.deepEqual(errors,[]);
        console.log(width,step,'passed');
    } finally {await context.close();}
}
launch(async browser=>{
    if (process.argv.includes('--stations')) return stations(browser,390);
    const widths=process.argv.slice(2).map(Number);
    for (const width of widths.length ? widths : [320,390,768,1440]) {
        await exercise(browser,width);
        await stations(browser,width);
        await regionalStation(browser,width);
    }
    console.log('PASS long addresses, locations, partial results and ambiguity');
}).catch(error=>{console.error(step, error.message.slice(0,380), error.stack.split('\n').find(t=>t.includes('places.cjs:')));process.exitCode=1;});
