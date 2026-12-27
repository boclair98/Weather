'use strict';

// A new guest context for each width. Default to the isolated fixture.
// Do not allow login, private APIs, geolocation, subscription writes or 3rd party analytics.
const {assert, site, capture, find, assertWidth, openPage, launch} = require('./browser-helpers.cjs');
const live = process.argv.includes('--production');
const origin = live ? 'https://weather.coders.kr' : site;
const widths = process.argv.slice(2).filter(a => /^\d+$/.test(a)).map(Number);
const kstDate = offset => new Date(Date.now() + (9 + 24 * offset) * 3600000).toISOString().slice(0,10);
const publicApis = /^\/api\/(?:locations\/search|weather\/(?:current|hourly|daily|warnings|mail-preview|decision-window|planner))$/;

function allowed(url) {
    if (url.origin === 'https://cdn.jsdelivr.net') return true;
    if (url.origin !== origin) return false;
    return url.pathname === '/' || publicApis.test(url.pathname) ||
        (live && url.pathname === '/__coders/support-badge.v1.css') ||
        /^\/(?:weather[\w.-]*|favicon\.svg|manifest\.webmanifest|offline\.html|service-worker[\w.-]*)$/.test(url.pathname);
}

async function run(browser, width) {
    const {context, page, errors} = await openPage(browser,width);
    const rejected = [];
    const failed = [];
    const tag = (live ? 'release-live-' : 'release-local-') + width;
    const check = stage => assertWidth(page,tag + ' ' + stage);
    const snap = stage => capture(page,tag + '-' + stage);
    const goTop = () => page.evaluate(() => window.scrollTo({top:0,behavior:'instant'}));
    page.setDefaultTimeout(30000);
    await context.route('**/*', route => {
        const request = route.request();
        const url = new URL(request.url());
        if (request.method() === 'GET' && allowed(url)) return route.continue();
        if (url.origin === origin) rejected.push([request.method(), url.pathname]);
        return route.abort();
    });
    page.on('response', response => {
        const url = new URL(response.url());
        if (url.origin === origin && response.status() >= 400) failed.push([url.pathname,response.status()]);
    });
    page.on('requestfailed',request => {
        const url = new URL(request.url());
        if (allowed(url) && request.failure()?.errorText !== 'net::ERR_ABORTED') {
            failed.push([url.pathname,request.failure()?.errorText]);
        }
    });
    const read = selector => page.locator(selector).innerText();
    const expectDay = async offset => {
        await page.waitForFunction(date =>
            document.querySelector('#hourlyWeather')?.dataset.forecastDate?.replaceAll('-','') === date &&
            document.querySelector('#weatherPreview[aria-busy="false"]') &&
            document.querySelector('#heroWeatherStatus[aria-busy="false"]') &&
            document.querySelector('#warningBanner[aria-busy="false"]') &&
            !document.querySelector('#heroWeatherTemperature').textContent.includes('--'),
            kstDate(offset).replaceAll('-',''));
        assert.equal(await page.getAttribute('.day-tab[aria-pressed="true"]','data-day-offset'),String(offset));
        assert.match(await read('#heroWeatherLocation'),/유성구/);
        assert.match(await read('#heroWeatherTemperature'),/\d/);
        assert.equal(await page.isVisible('#currentPending'),false);
        assert.match(await read('#heroTemperatureRange'),/하루 예보 · 최저 .*최고/);
        assert.doesNotMatch(await read('#heroOuter'),/확인 중/);
        assert.doesNotMatch(await read('#nextPrecipitation'),/확인 중/);
        if (offset === 0) {
            assert.match(await read('#heroWeatherStatus'),/^(현재|최근) 관측$/);
            assert.match(await read('#heroWeatherObservedAt'),/\d\d:\d\d/);
        } else {
            assert.doesNotMatch(await read('#heroWeatherCard'),/지금|현재 관측/);
        }
        if (offset || new Date(Date.now()+9*3600000).getUTCHours()<23) {
            await page.waitForSelector('#hourlyTrack .hourly-item');
        }
        await check('day ' + offset);
    };
    const captureAir = async theme => {
        const air = page.locator('.air-overview');
        await air.evaluate(el => el.scrollIntoView({block:'center',behavior:'instant'}));
        await check('air ' + theme);
        await snap('air-' + theme);
        await goTop();
    };
    const checkStation = async (station, theme) => {
        if (!station.endsWith(' 측정소')) return;
        const panel = page.locator('.letter-preview-details');
        const summary = panel.locator('summary');
        assert.equal(await panel.evaluate(el => el.open), false);
        await summary.focus();
        await page.keyboard.press('Enter');
        await page.waitForSelector('#briefingPreviewStyle dd');
        const values = await read('#briefingPreviewStyle');
        assert.ok(values.includes(station), 'Web/preview station mismatch');
        const timestamp = (await read('#airObservationContext')).match(/\d+월 \d+일 \d\d:\d\d/);
        if (timestamp) assert.ok(values.includes(timestamp[0]), 'Web/preview timestamp mismatch');
        await page.locator('#briefingPreviewStyle dd').filter({hasText:station}).scrollIntoViewIfNeeded();
        await check('air in preview ' + theme);
        if ([320,390,1440].includes(width)) await snap('mail-air-' + theme);
        await summary.focus();
        await page.keyboard.press('Space');
        await page.waitForSelector('#briefingPreviewStyle',{state:'hidden'});
    };
    const preview = async offset => {
        await page.click('#previewBriefing');
        await page.waitForSelector('#briefingPreviewDialog[open][aria-busy="false"]');
        assert.equal(await page.isVisible('#retryPreview'),false);
        const [,month,day] = kstDate(offset).split('-').map(Number);
        assert.ok((await read('#briefingPreviewDate')).includes(month+'월 '+day+'일'));
        assert.match(await read('#briefingPreviewTitle'),/유성구/);
        assert.ok((await read('#briefingPreviewTitle')).includes(['오늘','내일','모레'][offset]));
        await check('mail');
    };
    try {
        const response = await page.goto(origin+'/',{waitUntil:'domcontentloaded'});
        assert.equal(response.status(),200);
        assert.match(response.headers()['cache-control'] || '',/no-store/);
        await page.waitForSelector('#locationQuery');
        await page.evaluate(()=>document.fonts.ready);
        assert.equal(await page.getAttribute('link[rel=canonical]','href'),'https://weather.coders.kr/');
        assert.equal(await page.getAttribute('meta[property="og:image"]','content'),'https://weather.coders.kr/weather-share.png');
        await check('start');
        await snap('start');
        const first = await find(page,'대전 유성구');
        assert.match(await first.textContent(),/대전.*유성구.*행정구역/s);
        await check('search');
        await snap('search');
        await first.click();
        await expectDay(0);
        await goTop();
        const warning = await page.getAttribute('#warningBanner','data-status');
        assert.ok(['ACTIVE','SCHEDULED','NONE','CHECK_AREA','UNAVAILABLE','UNKNOWN_REGION'].includes(warning));
        assert.match(await page.getAttribute('#warningBanner a','href'),/^https:\/\/www\.weather\.go\.kr\//);
        const position = await page.evaluate(()=>{
            const bottom = id=> Math.round(document.querySelector(id).getBoundingClientRect().bottom);
            const nav = document.querySelector('#mobileWeatherNav').getBoundingClientRect();
            return {essentials:bottom('.weather-needs'),viewport:nav.height ? Math.round(nav.top) : innerHeight,
                firstHour:document.querySelector('#hourlyTrack .hourly-item')?bottom('#hourlyTrack .hourly-item'):null};
        });
        await snap('forecast');
        if ([320,390,1440].includes(width)) await captureAir('light');
        // A single normal status should leave clothing and supplies above the fixed menu.
        // Multiple or unresolved alerts can legitimately need more vertical space.
        const singleAlert = ['ACTIVE','SCHEDULED'].includes(warning)
            && await page.locator('#warningBanner .warning-times').count() === 1;
        if (width <= 430 && (warning === 'NONE' || singleAlert)) {
            assert.ok(position.essentials <= position.viewport,
                'Packing extends under the mobile bar '+JSON.stringify(position));
        }
        if (width >= 1440) {
            const temperature = await page.locator('#hourlyTrack .hourly-item strong').first().boundingBox();
            if (temperature) assert.ok(temperature.y + temperature.height <= position.viewport);
        }
        if (await page.isEnabled('#nextPrecipitation')) {
            const time = (await read('#nextPrecipitation')).match(/\d{2}:\d{2}/)?.[0];
            await page.click('#nextPrecipitation');
            await page.waitForSelector('#hourDetailDialog[open]');
            if (time) assert.ok((await read('#hourDetailTitle')).includes(time));
            await check('hour');
            await page.keyboard.press('Escape');
        }
        const stationLabel = async () => (await read('#weatherAirStation')).replace(/^에어코리아 · /, '').trim();
        if ([320,390,1440].includes(width)) {
            const station = await stationLabel();
            await preview(0);
            await checkStation(station, 'light');
            await page.keyboard.press('Escape');
        }
        const offset = width===320 || width===390 || width===1440 ? 2 : 1;
        await page.click('.day-tab[data-day-offset="'+offset+'"]');
        await expectDay(offset);
        if (width === 390 || width === 1440) {
            await preview(offset);
            await page.keyboard.press('Escape');
        }
        await page.click(await page.isVisible('#openWeatherMobile') ? '#openWeatherMobile' : '.day-tab[data-day-offset="0"]');
        await expectDay(0);
        await page.click('.weather-display-options summary');
        await page.click('#themeToggle');
        await page.waitForSelector('body[data-theme="dark"]');
        if (await page.locator('.weather-display-options').evaluate(el=>el.open)) {
            await page.click('.weather-display-options summary');
        }
        await goTop();
        await check('dark');
        await snap('dark');
        if ([320,390,1440].includes(width)) await captureAir('dark');
        const station = await stationLabel();
        if (!live) assert.equal(station,'대전 유성구 노은동 측정소');
        await preview(0);
        await snap('preview');
        await checkStation(station, 'dark');
        await page.click('#subscribePreview');
        await page.waitForSelector('#subscriptionIntro[open]');
        assert.match(await read('#subscriptionIntroDescription'),/로그인.*이메일 인증/s);
        await check('sign-in info');
        await snap('intro');
        await page.keyboard.press('Escape');
        assert.deepEqual(errors,[]);
        assert.deepEqual(rejected,[]);
        assert.deepEqual(failed,[]);
        console.log(tag,warning,JSON.stringify(position),'passed');
    } catch (e) {
        console.error(tag, {failed,rejected,pageErrors:errors.length});
        await snap('investigate').catch(()=>{});
        throw e;
    } finally {
        await context.close();
    }
}

launch(async browser=>{
    for (const width of widths.length ? widths : [320,360,390,430,768,1024,1440,1920]) await run(browser,width);
}).catch(e=>{
    console.error(e.name, e.message.slice(0,250),e.stack.split('\n').find(s=>s.includes('production.cjs:')));
    process.exitCode=1;
});
