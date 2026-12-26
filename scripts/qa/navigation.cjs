'use strict';

const {assert, site, viewport, capture, ready, find, assertWidth, openPage, launch} = require('./browser-helpers.cjs');

async function exercise(browser, width) {
    const {context,page,errors} = await openPage(browser,width);
    const click = selector => page.click(selector);
    const press = key => page.keyboard.press(key);
    const expectFocus = selector => page.waitForFunction(s=>document.activeElement?.matches(s),selector,{timeout:4000});
    const choose = async query => (await find(page,query)).click();
    const open = async () => {
        if (width < 600) await click('a[aria-label="검색 · 다른 지역 선택"]');
        else {
            await click('.place-switcher summary');
            await click('.place-search-action');
        }
        await expectFocus('#locationQuery');
    };
    const top = async district => {
        await ready(page);
        await expectFocus('#heroWeatherLocation');
        assert.ok((await page.locator('#heroWeatherLocation').innerText()).includes(district));
        const {y,bottom} = await page.evaluate(()=>({
            y: Math.round(document.querySelector('#heroWeatherLocation').getBoundingClientRect().top),
            bottom: document.querySelector('#heroWeatherTemperature').getBoundingClientRect().bottom
        }));
        assert.ok(y>=0 && bottom<viewport(width).height-70,'Hidden header: '+y+' to '+bottom);
    };
    await context.route('**/*',route=>new URL(route.request().url()).origin===site ? route.continue():route.abort());
    try {
        console.log(width, 'Restore preview trigger through the inline place search');
        await page.goto(site,{waitUntil:'domcontentloaded'});
        await click('#previewBriefing');
        await expectFocus('#locationQuery');
        await page.fill('#locationQuery','대전 유성구');
        await page.waitForSelector('#locationResults button');
        await press('ArrowDown');
        await press('Enter');
        await page.waitForSelector('#briefingPreviewDialog[aria-busy="false"]');
        assert.match(await page.innerText('#briefingPreviewDate'), /섭씨.*한국 시간/);
        await press('Escape');
        await top('유성구');
        await click('#previewBriefing');
        await page.waitForSelector('#briefingPreviewDialog[aria-busy="false"]');
        await press('Escape');
        await expectFocus('#previewBriefing');
        console.log(width, 'Select a second region from the bottom and then dismiss comparison search');
        await open();
        await choose('서울 강남구');
        await top('강남구');
        await capture(page,'bottom-search-return-'+width);
        await click('#compareWeather');
        await click('#compareFindPlace');
        await expectFocus('#locationQuery');
        await press('Escape');
        await page.waitForSelector('#weatherCompareDialog[open]');
        await press('Escape');
        await expectFocus('#compareWeather');
        await click('.day-tab[data-day-offset="1"]');
        await ready(page);
        const items = page.locator('.hourly-item');
        await items.first().focus();
        for(let index=0;index<Math.min(await items.count(),12);index++) {
            if (index) await press('Tab');
            await expectFocus('.hourly-item');
            assert.ok(await page.evaluate(()=>{
                const rect = document.activeElement.getBoundingClientRect();
                const clip = document.querySelector('.hourly-scroll').getBoundingClientRect();
                return rect.left>=clip.left-1 && rect.right<=clip.right+1;
            }), 'Partially clipped Tab stop '+index);
        }
        await press('Shift+Tab');
        await press('ArrowLeft');
        await expectFocus('.hourly-item');
        console.log(width, 'Select via keyboard at a reduced viewport height, then restore viewport');
        await page.evaluate(()=>localStorage.clear());
        await page.goto(site,{waitUntil:'domcontentloaded'});
        await page.setViewportSize({width,height:375});
        await page.fill('#locationQuery','대전 유성구');
        await page.waitForSelector('#locationResults button');
        await press('ArrowDown');
        await press('Enter');
        await expectFocus('#heroWeatherLocation');
        await page.setViewportSize(viewport(width));
        await top('유성구');
        await capture(page,'keyboard-selected-'+width);
        await assertWidth(page,'after keyboard');
        await page.goto(site+'/?source=share&nx=60&ny=127&location=공유서울&day=1');
        await ready(page);
        assert.match(await page.innerText('#heroWeatherLocation'), /공유서울/);
        await open();
        await choose('대전 유성구');
        await top('유성구');
        assert.equal(new URL(page.url()).searchParams.has('source'),false);
        await page.reload({waitUntil:'domcontentloaded'});
        await ready(page);
        assert.match(await page.innerText('#heroWeatherLocation'),/유성구/);
        await context.setGeolocation({latitude:37.498,longitude:127.027});
        await context.grantPermissions(['geolocation'],{origin:site});
        await open();
        await click('#currentLocation');
        await top('역삼동');
        assert.deepEqual(errors,[]);
    } catch(e) {
        await capture(page,'navigation-fail-'+width);
        console.log(await page.evaluate(()=>({focused:document.activeElement?.id,scrollY,dialog:document.querySelector('dialog[open]')?.id})));
        throw e;
    } finally { await context.close(); }
}
launch(async browser=>{
    for(const width of [320,390,1440]) await exercise(browser,width);
    console.log('PASS keyboard, dialogs, shared links, geolocation and visible headings');
}).catch(e=>{console.error(e.stack);process.exitCode=1;});
