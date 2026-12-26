'use strict';

const engines = require('playwright-core');
const {site, assert, capture, ready, find, assertWidth, openPage} = require('./browser-helpers.cjs');

async function check(browser, engine, width) {
    const {context,page,errors} = await openPage(browser,width,{
        isMobile: engine === 'webkit' && width <= 430, timezoneId:'America/Los_Angeles',
        hasTouch: width <= 430, locale:'ko-KR'
    });
    const label = engine + '-' + width;
    const close = () => page.keyboard.press('Escape');
    const day = offset => '.day-tab[data-day-offset="' + offset + '"]';
    const text = id => page.locator('#'+id).textContent();
    try {
        await context.route('**/*', route=>new URL(route.request().url()).origin === site ? route.continue() : route.abort());
        await page.goto(site,{waitUntil:'domcontentloaded'});
        await assertWidth(page,label+' first');
        const first = await find(page,'대전 유성구');
        assert.match(await first.textContent(), /행정구역/);
        await first.click();
        await ready(page);
        await assertWidth(page,label+' forecast');
        assert.match(await text('warningBanner'),/한파주의보/);
        await capture(page,label+'-forecast');
        await page.click(day(2));
        await ready(page);
        await page.waitForFunction(()=>document.querySelector('#nextPrecipitation').textContent.includes('18:00'));
        await page.click('#nextPrecipitation');
        await page.waitForSelector('#hourDetailDialog[open]');
        assert.match(await text('hourDetailBody'),/흐림.*눈/);
        await close();
        await page.waitForFunction(()=>document.activeElement?.matches('.hourly-item[data-time="18:00"]'));
        await page.click(width<600?'#openWeatherMobile':day(0));
        await ready(page);
        await page.waitForFunction(()=>document.querySelector('#heroWeatherStatus').textContent.includes('관측'));
        assert.equal(await page.getAttribute(day(0),'aria-pressed'),'true');
        await page.click('#compareWeather');
        await page.selectOption('#compareDay','1');
        await page.selectOption('#compareTime','18:00');
        await page.click('#compareFindPlace');
        await (await find(page,'서울 강남구')).click();
        await page.click('#runWeatherCompare');
        await page.waitForSelector('#compareSummary .compare-row:nth-child(2)');
        assert.match(await text('compareResults'), /흐림.*눈/);
        await assertWidth(page,label+' compare');
        await capture(page,label+'-compare');
        await close();
        await page.click('#previewBriefing');
        await page.waitForSelector('#briefingPreviewDialog[aria-busy="false"]');
        assert.match(await text('briefingPreviewTitle'),/유성구/);
        assert.equal(await page.isVisible('#retryPreview'),false);
        await assertWidth(page,label+' preview');
        await capture(page,label+'-preview');
        await page.click('#subscribePreview');
        await page.waitForSelector('#subscriptionIntro[open]');
        await assertWidth(page,label+' intro');
        await close();
        await page.waitForSelector('#subscriptionIntro',{state:'hidden'});
        assert.deepEqual(errors,[]);
        console.log('PASS',engine,browser.version(),width);
    } catch (error) {
        await capture(page,label+'-failure');
        if (errors.length) console.error(errors);
        throw error;
    } finally {
        await context.close();
    }
}
(async () => {
    for (const name of process.argv.length>2 ? process.argv.slice(2) : ['webkit','firefox']) {
        const browser = await engines[name].launch({headless:true});
        try {
            for (const width of [320,390,768,1440]) await check(browser,name,width);
        } finally {
            await browser.close();
        }
    }
})().catch(e=>{console.error(e.name,e.message.slice(0,390),e.stack.split('\n').find(line=>line.includes('engines.cjs:')));process.exitCode=1;});
