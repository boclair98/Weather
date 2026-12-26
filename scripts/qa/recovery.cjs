'use strict';

// Browser-only fault injection against the loopback fixture. All other hosts are blocked.
const {assert,site,capture,ready,find,assertWidth,openPage,launch} = require('./browser-helpers.cjs');
const kst = offset => new Date(Date.now() + (9 + offset * 24)*3600000).toISOString().slice(0,10);
const sleep = ms => new Promise(resolve=>setTimeout(resolve,ms));
function barrier() {
    let release;
    const promise = new Promise(resolve=>{release=resolve;});
    return {promise,release};
}
let stage;
async function exercise(browser) {
    const {context,page,errors} = await openPage(browser,390);
    const log = value => {stage=value;console.log(value);};
    const click = selector => page.click(selector);
    const query = selector => page.locator(selector);
    const text = selector => query(selector).innerText();
    const hidden = selector => query(selector).waitFor({state:'hidden'});
    const visible = selector => query(selector).waitFor({state:'visible'});
    const failed = new Set();
    const requests = [];
    const stubs = new Map();
    const expectRequests = keys => assert.deepEqual(requests.splice(0).sort(),keys.sort());
    const reset = () => {requests.length = 0;};
    await context.route('**/*',async route=>{
        const url = new URL(route.request().url());
        if (url.origin!==site) return route.abort();
        if (!url.pathname.startsWith('/api/')) return route.continue();
        const key = url.pathname.split('/').pop();
        requests.push(key);
        if (failed.has(key)) return route.fulfill({status:503,json:{message:'격리된 테스트 연결 장애'}});
        if (!stubs.has(key)) return route.continue();
        return stubs.get(key)(route,url.searchParams);
    });
    try {
        log('Recover from search failure without discarding input or late autocomplete results');
        await page.goto(site,{waitUntil:'domcontentloaded'});
        failed.add('search');
        await page.fill('#locationQuery','대전 유성구');
        await click('#searchLocation');
        await visible('#searchResult.error');
        assert.equal(await page.inputValue('#locationQuery'),'대전 유성구');
        await capture(page,'search-error-390');
        failed.clear();
        const sent = barrier(), slow = barrier(), finished = barrier();
        stubs.set('search',async(route,params)=>{
            if (params.get('query')!=='서울 강남구') return route.continue();
            const response = await route.fetch();
            sent.release();
            await slow.promise;
            await route.fulfill({response}).catch(()=>{});
            finished.release();
        });
        await page.fill('#locationQuery','서울 강남구');
        await Promise.race([sent.promise,sleep(12000).then(()=>{throw Error('Autocomplete not started');})]);
        const first = await find(page,'대전 유성구');
        slow.release();
        await finished.promise;
        assert.match(await first.innerText(),/유성구/);
        assert.doesNotMatch(await text('#locationResults'),/강남구/);
        stubs.clear();

        log('Failed warnings and daily data leave current observations and hourly data usable');
        reset();
        failed.add('warnings');
        failed.add('daily');
        await first.click();
        await ready(page);
        await visible('#dailyError');
        await visible('#warningBanner .retry-source');
        await page.waitForFunction(()=>document.querySelector('#heroWeatherStatus').textContent.includes('현재 관측'));
        assert.equal(await page.getAttribute('#warningBanner','data-status'),'UNAVAILABLE');
        assert.match(await text('#warningBanner'),/조회 실패/);
        assert.doesNotMatch(await text('#warningBanner'),/특보 없음/);
        assert.match(await text('#heroWeatherTemperature'),/-11/);
        assert.ok(await query('#hourlyTrack .hourly-item').count());
        await assertWidth(page,'partial');
        await capture(page,'partial-390');
        expectRequests(['current','daily','warnings','hourly']);
        failed.delete('warnings');
        await click('#warningBanner .retry-source');
        await visible('#warningBanner[data-status="ACTIVE"]');
        expectRequests(['warnings']);
        failed.delete('daily');
        await click('#retryDaily');
        await hidden('#dailyError');
        await ready(page);
        await page.waitForFunction(()=>document.querySelector('#weatherAirStation').innerText.includes('유성구'));
        expectRequests(['daily']);

        log('Independent retries for current, hourly, mail and missing air measurement time');
        failed.add('hourly');
        failed.add('current');
        failed.add('mail-preview');
        stubs.set('daily',async route=>{
            const response = await route.fetch();
            const json = await response.json();
            for(const key of ['morning','afternoon','evening']) {
                Object.assign(json[key], {airQualityStatus:'UNKNOWN_TIME',airQualityObservedAt:null,
                    pm10Value:null,pm10Grade:null,pm25Value:null,pm25Grade:null});
            }
            await route.fulfill({response,json});
        });
        await click('#refreshWeather');
        await visible('#hourlyError');
        await visible('#currentError');
        await visible('#retryAir');
        await visible('#weatherPreview[aria-busy="false"]');
        assert.match(await text('#heroWeatherStatus'),/예보/);
        assert.doesNotMatch(await text('#airReadings'),/좋음|0µg|NaN/);
        assert.match(await text('#weatherAir'),/시각 미확인/);
        assert.match(await text('#heroWeatherObservedAt'),/발표/);
        await assertWidth(page,'missing measurement');
        assert.match(await page.textContent('#weatherLetterRain'),/시간별 강수확률 자료 없음/);
        await capture(page,'retry-390');
        expectRequests(['current','daily','warnings','hourly']);
        stubs.clear();
        await click('#retryAir');
        await hidden('#retryAir');
        assert.match(await text('#airObservationContext'), /관측 .+:\d\d/);
        expectRequests(['daily']);
        await click('#retryCurrent');
        await visible('#currentError');
        assert.match(await text('#heroWeatherObservedAt'),/발표/);
        expectRequests(['current']);
        failed.delete('current');
        await click('#retryCurrent');
        await page.waitForFunction(()=>document.querySelector('#heroWeatherStatus').innerText==='현재 관측');
        expectRequests(['current']);
        failed.delete('hourly');
        await click('#retryHourly');
        await ready(page);
        expectRequests(['hourly']);
        await click('#previewBriefing');
        await visible('#retryPreview');
        assert.doesNotMatch(await text('#briefingPreviewDecisionDetail'),/°/);
        failed.delete('mail-preview');
        await click('#retryPreview');
        await page.waitForFunction(()=>document.querySelector('#briefingPreviewDecisionDetail').textContent.includes('°'));
        expectRequests(['mail-preview','mail-preview']);
        await page.keyboard.press('Escape');

        log('Region-specific cached forecast includes timestamp, disables recommendations and clears after retry');
        failed.add('daily');
        await click('#refreshWeather');
        await visible('#snapshotNote.visible');
        await ready(page);
        assert.match(await text('#snapshotNote'), /\d\d:\d\d.*저장/);
        await click('.secondary-insights summary');
        assert.match(await text('#goOutWindowTime'), /보류/);
        await click('.secondary-insights summary');
        await assertWidth(page,'cache');
        await capture(page,'cached-390');
        failed.clear();
        await click('#retryDaily');
        await ready(page);
        await hidden('#snapshotNote.visible');

        log('Resolve a slow reply after the last region wins');
        const warm = barrier(), gate = barrier(), completed = barrier();
        stubs.set('current',async(route,params)=>{
            if (!params.get('locationName').includes('유성구')) return route.continue();
            const response = await route.fetch();
            warm.release();
            await gate.promise;
            await route.fulfill({response}).catch(()=>{});
            completed.release();
        });
        await click('#refreshWeather');
        await Promise.race([warm.promise,sleep(12000).then(()=>{throw Error('Current request stalled');})]);
        await click('.place-switcher summary');
        await click('.place-search-action');
        failed.add('daily');
        await (await find(page,'서울 강남구')).click();
        await ready(page);
        await visible('#dailyError');
        gate.release();
        await completed.promise;
        await page.waitForFunction(()=>document.querySelector('#heroWeatherStatus').textContent.includes('관측'));
        await hidden('#snapshotNote.visible');
        assert.match(await text('#heroWeatherLocation'),/강남구/);
        assert.equal(await page.getAttribute('#warningBanner','data-status'),'NONE');
        assert.match(await text('#heroWeatherTemperature'),/20/);
        assert.doesNotMatch(await text('#heroWeatherCard'),/유성구|한파주의보|-11/);
        failed.clear();
        stubs.clear();
        await click('#retryDaily');
        await ready(page);
        await page.waitForFunction(()=>document.querySelector('#weatherAirStation').textContent.includes('강남구'));

        log('Missing hour, mixed rain and wind, sustained tab and stale observation');
        stubs.set('hourly',async route=>{
            const response = await route.fetch();
            const json = await response.json();
            json.hours = json.hours.filter(h=>h.time!=='15:00');
            await route.fulfill({response,json});
        });
        await click('.day-tab[data-day-offset="1"]');
        await ready(page);
        assert.match(await text('#nextPrecipitation'), /일부 미확인/);
        assert.match(await page.textContent('#weatherLetterRain'), /확인한 시각만/);
        assert.doesNotMatch(await text('#heroWeatherCard'),/비·눈 예보 없음/);
        stubs.set('hourly',async route=>{
            const response = await route.fetch();
            const json = await response.json();
            Object.assign(json.hours.find(h=>h.time==='18:00'),{precipitation:'비',windSpeed:9,precipitationProbability:90});
            await route.fulfill({response,json});
        });
        await click('#refreshWeather');
        await ready(page);
        assert.match(await text('#nextPrecipitation'),/15:00.*비/);
        assert.match(await text('#heroEssentials'),/방수 겉옷/);
        assert.doesNotMatch(await text('#heroEssentials'),/우산/);
        stubs.clear();
        await page.clock.setFixedTime(new Date(kst(0)+'T03:12:00+09:00'));
        await click('.day-tab[data-day-offset="0"]');
        await ready(page);
        stubs.set('current',async route=>{
            const response = await route.fetch();
            const json = await response.json();
            json.observedAt = kst(0)+'T03:00:00+09:00';
            await route.fulfill({response,json});
        });
        reset();
        await page.clock.setFixedTime(new Date(kst(0)+'T18:01:00+09:00'));
        await page.evaluate(()=>document.dispatchEvent(new Event('visibilitychange')));
        await ready(page);
        await page.waitForFunction(()=>document.querySelector('#heroWeatherStatus').textContent==='최근 관측');
        assert.equal(await page.locator('#hourlyTrack button').first().getAttribute('data-time'),'19:00');
        assert.doesNotMatch(await text('#nextPrecipitation'),/15:00|18:00/);
        assert.ok(['current','warnings','daily','hourly'].every(k=>requests.includes(k)));
        stubs.clear();

        log('Korean midnight after tab suspension invalidates dates, details and cached requests');
        await page.clock.setFixedTime(new Date(kst(-1)+'T23:59:58+09:00'));
        await page.reload({waitUntil:'domcontentloaded'});
        await visible('#heroWeatherLocation');
        await click('.day-tab[data-day-offset="1"]');
        await page.waitForFunction(()=>document.querySelector('.day-tab[aria-pressed=true]').dataset.dayOffset==='1');
        await page.clock.setFixedTime(new Date());
        reset();
        await page.evaluate(()=>document.dispatchEvent(new Event('visibilitychange')));
        await ready(page);
        await page.waitForFunction(()=>document.querySelector('#heroWeatherStatus').textContent==='현재 관측');
        assert.equal(await page.getAttribute('.day-tab[aria-pressed="true"]','data-day-offset'),'0');
        assert.equal((await page.getAttribute('#hourlyWeather','data-forecast-date')).replaceAll('-',''),kst(0).replaceAll('-',''));
        assert.equal(await page.getAttribute('#decisionDate','min'),kst(0));
        assert.ok(['current','warnings','daily','hourly'].every(k=>requests.includes(k)));
        await assertWidth(page,'midnight');
        assert.deepEqual(errors,[]);
        console.log('PASS recovery, isolation and midnight');
    } catch (error) {
        await capture(page,'recovery-failure');
        console.log('App errors',errors,'requests',requests.slice(-10));
        throw error;
    } finally {
        await context.close();
    }
}
launch(exercise).catch(error=>{console.error(stage,error);process.exitCode=1;});
