'use strict';

const fs = require('node:fs');
const {assert,site,capture,ready,find,assertWidth,openPage,launch} = require('./browser-helpers.cjs');
const kst = offset => new Date(Date.now() + (9 + offset * 24) * 3600000).toISOString().slice(0,10);
let step;

async function exercise(browser, width) {
    const {context, page, errors} = await openPage(browser, width, {permissions:[], timezoneId:'America/Los_Angeles'});
    const log = s => {step = s; console.log(width,step);};
    const press = key => page.keyboard.press(key);
    const click = selector => page.click(selector);
    const text = selector => page.locator(selector).innerText();
    const focusIs = selector => page.waitForFunction(s=>document.activeElement?.matches(s),selector);
    const expectDay = async offset => {
        await page.waitForFunction(date=>
            document.querySelector('#hourlyWeather').dataset.forecastDate?.replaceAll('-','') === date,
            kst(offset).replaceAll('-',''));
        await ready(page);
        assert.equal(await page.locator('.day-tab[aria-pressed="true"]').getAttribute('data-day-offset'), String(offset));
    };
    const openSettings = async () => {
        if (!await page.locator('.weather-display-options').evaluate(e=>e.open)) await click('.weather-display-options summary');
    };
    const requestSearch = async () => {
        await click('.place-switcher summary');
        await click('.place-search-action');
        await page.waitForSelector('#weatherSearch[open]');
    };
    async function validateCalendar(button,targetDate) {
        const [download] = await Promise.all([page.waitForEvent('download'), click(button)]);
        assert.ok(download.suggestedFilename().endsWith('.ics'));
        const calendar = fs.readFileSync(await download.path(),'utf8');
        assert.ok(calendar.split('\r\n').every(s=>Buffer.byteLength(s,'utf8')<=75));
        assert.match(calendar,/BEGIN:VTIMEZONE[\s\S]*TZID:Asia\/Seoul/);
        assert.match(calendar,/DTSTART;TZID=Asia\/Seoul:\d{8}T\d{6}/);
        if (targetDate) assert.ok(calendar.includes('DTSTART;TZID=Asia/Seoul:'+targetDate.replaceAll('-','')+'T'));
        assert.match(calendar,/DTEND;TZID=Asia\/Seoul:\d{8}T\d{6}/);
        assert.doesNotMatch(calendar,/undefined|null|NaN/);
        await download.delete();
    }
    await context.route('**/*',route=>new URL(route.request().url()).origin === site ? route.continue() : route.abort());
    try {
        log('Location denied, empty query, reset, no match, autocomplete and keyboard');
        await page.goto(site,{waitUntil:'domcontentloaded'});
        await click('#currentLocation');
        await page.waitForSelector('#searchResult.error');
        assert.match(await text('#searchResult'), /권한/);
        await click('#searchLocation');
        assert.match(await text('#searchResult'),/입력/);
        await page.fill('#locationQuery','없는지역xyz');
        assert.equal((await text('#searchResult')).trim(),'');
        await page.waitForFunction(()=>document.querySelector('#locationMeta').innerText.includes('없어요'));
        await click('#clearLocationQuery');
        await focusIs('#locationQuery');
        await page.fill('#locationQuery','강남역');
        await page.waitForSelector('#locationResults button');
        const stations = await page.locator('#locationResults button').allInnerTexts();
        assert.equal(stations.filter(s=>s.includes('강남역')).length,1);
        assert.match(stations[0],/역/);
        await page.fill('#locationQuery','대전 유성구');
        await page.waitForFunction(()=>document.querySelector('#locationResults button')?.innerText.includes('유성구'));
        const choices = await page.locator('#locationResults button').allInnerTexts();
        assert.ok(choices[0].includes('행정구역') && choices[0].includes('대전') && choices[0].includes('유성구'));
        assert.ok(choices.some(s=>s.includes('주소')) && choices.some(s=>s.includes('장소')));
        assert.equal(choices.filter(s=>s.includes('온천탕')).length,1);
        await press('ArrowDown');
        await focusIs('#locationResults button:first-child');
        assert.ok(await page.evaluate(()=>getComputedStyle(document.activeElement).outlineStyle!=='none'));
        await press('Tab');
        await press('Shift+Tab');
        await focusIs('#locationResults button:first-child');
        await press('Enter');
        await expectDay(0);
        log('Alert and daily advice, save and focus restoration');
        assert.equal(await page.getAttribute('#warningBanner','data-status'),'ACTIVE');
        const warning = await page.textContent('#warningBanner');
        assert.ok(['한파주의보','발표','발효','대전'].every(t=>warning.includes(t)));
        assert.match(await page.getAttribute('#warningBanner a','href'),/^https:\/\/(www\.)?weather\.go\.kr\//);
        assert.doesNotMatch(await text('#heroWeatherCard'),/한파주의보이|가벼운 겉옷|null|NaN/);
        await click('.secondary-insights summary');
        assert.match(await text('#goOutWindowTime'), /추천 보류/);
        await click('.secondary-insights summary');
        await click('.advanced-tools summary');
        await page.fill('#decisionDate',kst(1));
        await page.fill('#decisionTime','18:00');
        await click('#loadDecisionWindow');
        await page.waitForSelector('#decisionResult');
        assert.equal(await page.isDisabled('#addDecisionCalendar'),true);
        assert.match(await text('#decisionCandidates'),/한파주의보 · 발효/);
        assert.doesNotMatch(await text('#decisionCandidates'),/한파주의보.*한파주의보.*발효|여러 기상 위험/);
        await page.locator('#decisionBasis summary').focus();
        await press('Enter');
        await page.waitForSelector('#decisionBasis[open]');
        assert.match(await text('#decisionScoreRows'),/기상특보.*55점 감점/);
        assert.match(await text('#decisionScoreRows'),/추정 체감.*°C/);
        await assertWidth(page,'cold hold includes forecast and alert');
        await page.locator('#decisionCandidates').evaluate(el=>el.scrollIntoView({block:'start',behavior:'instant'}));
        await capture(page,'decision-warning-'+width);
        await click('.advanced-tools summary');
        await click('#favoriteLocation');
        assert.equal(await page.getAttribute('#favoriteLocation','aria-pressed'),'true');
        await requestSearch();
        await focusIs('#locationQuery');
        assert.equal(await page.locator('.saved-location-remove[aria-label*="저장 해제"]').count(),1);
        await press('Escape');
        await focusIs('.place-switcher summary');
        await press('Space');
        await press('Escape');
        await focusIs('.place-switcher summary');
        await assertWidth(page,'initial save');

        log('Evening snow link, hourly details, future dates and return to Korean today');
        for (const offset of [1,2]) {
            await click('.day-tab[data-day-offset="'+offset+'"]');
            await expectDay(offset);
            assert.doesNotMatch(await text('#heroWeatherCard'),/지금|현재 관측/);
            assert.match(await text('#nextPrecipitation'),/18:00.*눈/);
            await click('#nextPrecipitation');
            await page.waitForSelector('#hourDetailDialog[open]');
            assert.match(await text('#hourDetailTitle'),/18:00/);
            assert.match(await text('#hourDetailBody'),/흐림.*눈/);
            assert.ok((await text('#hourDetailTitle')).replaceAll('-','').includes(kst(offset).replaceAll('-','')));
            await assertWidth(page,'snow detail');
            if (offset===1) await capture(page,'snow-'+width);
            await press('Escape');
            await focusIs('.hourly-item[data-time="18:00"]');
            await press('ArrowLeft');
            await focusIs('.hourly-item[data-time="17:00"]');
            await click('#previewBriefing');
            await page.waitForSelector('#briefingPreviewDialog[aria-busy="false"]');
            const futurePreview = await text('#briefingPreviewDate');
            assert.ok(await page.evaluate(()=>Math.abs(document.querySelector('#subscribePreview').getBoundingClientRect().top -
                document.querySelector('#closeBriefingPreview').getBoundingClientRect().top)<3),'Preview controls must align');
            const [,month,day] = kst(offset).split('-').map(Number);
            assert.ok(futurePreview.includes(month+'월 '+day+'일'));
            assert.ok((await text('#briefingPreviewTitle')).includes(offset===1?'내일':'모레'));
            await press('Escape');
            await click(width<600?'#openWeatherMobile':'.day-tab[data-day-offset="0"]');
            await expectDay(0);
            await page.waitForFunction(()=>document.querySelector('#heroWeatherStatus').textContent.includes('관측'));
            assert.match(await text('#hourlyHeadline'),/남은 시간/);
            await click('#previewBriefing');
            await page.waitForSelector('#briefingPreviewDialog[aria-busy="false"]');
            const todayPreview = await text('#briefingPreviewDate');
            assert.notEqual(todayPreview,futurePreview);
            await press('Escape');
        }

        log('Add another place and resume comparison with original date, hour and checks');
        await click('#compareWeather');
        await page.selectOption('#compareDay','1');
        await page.selectOption('#compareTime','18:00');
        await click('#compareFindPlace');
        await (await find(page,'서울 강남구')).click();
        await page.waitForSelector('#weatherCompareDialog[open]');
        assert.equal(await page.inputValue('#compareDay'),'1');
        assert.equal(await page.inputValue('#compareTime'),'18:00');
        assert.equal(await page.locator('#comparePlaceChoices input:checked').count(),2);
        await click('#runWeatherCompare');
        await page.waitForSelector('#compareSummary .compare-row:nth-child(2)');
        const comparison = await text('#compareSummary');
        assert.ok(['유성구','강남구','31°C 높음','30%','10%'].every(s=>comparison.includes(s)));
        assert.match(await text('#compareResults'), /흐림.*눈/);
        await assertWidth(page,'compare');
        await focusIs('#compareSummary');
        assert.ok(await page.evaluate(()=>{
            const rect = s => document.querySelector(s).getBoundingClientRect();
            return rect('#compareSummary').bottom <= rect('#weatherCompareDialog').bottom &&
                rect('#compareStatus').top >= rect('#weatherCompareDialog .compare-heading').bottom;
        }), 'Both locations and time are visible together');
        await capture(page,'compare-'+width);
        await page.locator('.compare-card').filter({hasText:'강남구'}).locator('.compare-view').click();
        await expectDay(1);
        assert.match(await text('#heroWeatherLocation'), /강남구/);
        await page.reload({waitUntil:'domcontentloaded'});
        await ready(page);
        assert.match(await text('#heroWeatherLocation'), /강남구/);
        await requestSearch();
        await click('.saved-location-remove[aria-label*="강남구"][aria-label*="최근 기록 삭제"]');
        assert.equal(await page.locator('.saved-location-remove[aria-label*="최근 기록 삭제"]').count(),0);
        assert.equal(await page.locator('.saved-location-remove[aria-label*="저장 해제"]').count(),1);
        await press('Escape');

        log('Invalidate 02:00, recalculate 18:00, save local iCalendar and check planner');
        await click('.advanced-tools summary');
        await page.fill('#decisionDate',kst(1));
        await page.fill('#decisionTime','02:00');
        await click('#loadDecisionWindow');
        await page.waitForSelector('#decisionResult');
        assert.match(await text('#decisionRationale'),/02:00/);
        const basisToggle = page.locator('#decisionBasis summary');
        await basisToggle.focus();
        await press('Enter');
        await page.waitForSelector('#decisionBasis[open]');
        assert.match(await text('#decisionScoreRows'),/02:00 출발/);
        await page.fill('#decisionTime','18:00');
        assert.equal(await page.isVisible('#decisionResult'),false);
        assert.equal(await page.locator('#decisionBasis[open]').count(),0);
        assert.equal(await page.locator('#decisionScoreRows li').count(),0);
        assert.equal(await page.isDisabled('#addDecisionCalendar'),true);
        await click('#loadDecisionWindow');
        await page.waitForSelector('#decisionResult');
        const reason = await text('#decisionRationale');
        assert.ok(['18:00','°C','%'].every(t=>reason.includes(t)) && !reason.includes('02:00'));
        assert.match(reason,/체감/);
        assert.equal(await page.isEnabled('#addDecisionCalendar'),true);
        await basisToggle.focus();
        await press('Space');
        await page.waitForSelector('#decisionBasis[open]');
        assert.match(await text('#decisionScoreRule'),/100점.*20점/);
        const scoreRows = await text('#decisionScoreRows');
        assert.match(scoreRows,/18:00 출발/);
        assert.doesNotMatch(scoreRows,/02:00 출발|undefined|null|NaN/);
        assert.equal(await page.locator('#decisionScoreRows li').count(),
            await page.locator('#decisionCandidates article').count());
        await page.locator('#decisionBasis').evaluate(el=>el.scrollIntoView({block:'center',behavior:'instant'}));
        await assertWidth(page,'hourly score evidence');
        await capture(page,'decision-basis-'+width);
        await press('Enter');
        await validateCalendar('#addDecisionCalendar',kst(1));
        assert.match(await text('#scheduleDateNote'),new RegExp(kst(1)));
        await assertWidth(page,'time decision');
        await page.locator('#decisionResult').scrollIntoViewIfNeeded();
        await capture(page,'decision-'+width);
        await page.waitForSelector('#plannerDays .planner-day:nth-child(3)');
        assert.match(await text('#plannerQuality'),/강수확률.*특보와 공기질 제외/);
        await validateCalendar('#addPlannerCalendar');

        log('Change both route endpoints, cross midnight and convert existing results');
        await page.fill('#routeDate',kst(1));
        await page.fill('#routeTime','23:30');
        await page.fill('#routeDuration','120');
        await page.fill('#routeOrigin','대전 유성구');
        await page.fill('#routeDestination','서울 강남구');
        await click('#loadRouteBriefing');
        await page.waitForSelector('#routeResult');
        const metrics = await text('#routeMetrics');
        assert.ok([kst(1)+' 23:30',kst(2)+' 01:30','유성구','강남구','°C'].every(t=>metrics.includes(t)));
        assert.equal(metrics.match(/강수확률/g)?.length,2);
        await page.fill('#routeOrigin','서울 강남구');
        assert.equal(await page.isVisible('#routeResult'),false);
        await page.fill('#routeDestination','대전 유성구');
        await page.fill('#routeTime','15:00');
        await page.fill('#routeDuration','180');
        await click('#loadRouteBriefing');
        await page.waitForSelector('#routeResult');
        assert.match(await text('#routeMetrics'),/15:00.*강남구[\s\S]*80%[\s\S]*18:00.*유성구[\s\S]*눈[\s\S]*30%/);
        await openSettings();
        await click('#unitToggle');
        await page.waitForFunction(()=>document.querySelector('#routeMetrics').textContent.includes('°F'));
        for(const selector of ['#routeResult','#decisionResult','#weatherDecisionDetail','#plannerDays','#hourlyTrack','#heroWeatherCard']) {
            const value = await page.textContent(selector);
            assert.doesNotMatch(value,/°C|℃|null%|undefined|NaN/,selector);
        }
        assert.match(await text('#decisionRationale'),/체감.*°F/);
        await assertWidth(page,'route');
        await page.locator('#routeResult').scrollIntoViewIfNeeded();
        await capture(page,'route-'+width);

        log('Verify rain deductions, scoring time, Fahrenheit and keyboard in both themes');
        await page.fill('#decisionTime','15:00');
        await click('#loadDecisionWindow');
        await page.waitForSelector('#decisionResult');
        await basisToggle.focus();
        await press('Enter');
        await page.waitForSelector('#decisionBasis[open]');
        assert.match(await text('#decisionScoreRows'),/15:00 출발/);
        assert.match(await text('#decisionScoreRows'),/높은 강수확률.*80%/);
        assert.doesNotMatch(await text('#decisionResult'),/°C|여러 기상 위험|쾌적/);
        assert.match(await text('#decisionCandidates'),/체감 .*°F/);
        await page.evaluate(require('axe-core').source);
        for (const theme of ['light','dark']) {
            if (theme==='dark') {
                await openSettings();
                await click('#themeToggle');
                await page.waitForSelector('body[data-theme="dark"]');
            }
            await page.locator('#decisionBasis').evaluate(el=>el.scrollIntoView({block:'center',behavior:'instant'}));
            await assertWidth(page,'score details '+theme);
            await capture(page,'basis-'+width+'-'+theme);
            const violations = await page.evaluate(async () => {
                const results = await window.axe.run(document.querySelector('#decisionResult'), {
                    runOnly:{type:'tag',values:['wcag2a','wcag2aa','wcag21a','wcag21aa','wcag22aa']},
                    resultTypes:['violations']
                });
                return results.violations.map(v=>[v.id,v.nodes.map(n=>n.target)]);
            });
            assert.deepEqual(violations,[]);
        }
        assert.deepEqual(errors,[]);
        console.log('PASS', width);
    } catch (e) {
        await capture(page,'flow-failure-'+width);
        console.log('Browser',errors,await page.evaluate(()=>({
            focus: document.activeElement?.id || document.activeElement?.className,
            errors: [...document.querySelectorAll('#decisionError,#routeError,#searchResult,#hourlyError,#compareStatus,#plannerError')]
                .filter(el=>el.getClientRects().length).map(el=>el.innerText).slice(0,6)
        })));
        throw e;
    } finally {
        await context.close();
    }
}
launch(async browser=>{
    for(const width of process.argv.length > 2 ? process.argv.slice(2).map(Number) : [320,390,1440]) await exercise(browser,width);
}).catch(e=>{console.error(step,e);process.exitCode=1;});
