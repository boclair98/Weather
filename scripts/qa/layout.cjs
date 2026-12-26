'use strict';

// Uses a loopback fixture. No real accounts, subscriptions, or location data.
const {assert, site, capture, viewport, ready, find, assertWidth, openPage, launch} = require('./browser-helpers.cjs');
const axe = require('axe-core');
const fs = require('node:fs');
const path = require('node:path');
const widths = process.argv.includes('--sample') ? [390,1440,320] : [320,360,390,430,768,1024,1440,1920];
const summary = [];
const problems = new Set();

async function assess(page, stage, checkAxe = false) {
    const data = await page.evaluate(() => {
        const name = el => el.id || el.classList[0] || el.localName + ':' + el.innerText.slice(0,12);
        const canSee = el => el.checkVisibility() && el.getBoundingClientRect().width > 0;
        const relevant = [...document.querySelectorAll('body *')].filter(el =>
            canSee(el) && !el.closest('.hourly-scroll, .visually-hidden, .skip-link, svg') &&
            !(el.closest('details:not([open])') && !el.closest('summary')));
        const overflow = relevant.filter(el => el.clientWidth &&
            el.scrollWidth > el.clientWidth + 2 && !el.matches('input,textarea,select'))
            .map(el => name(el) + ':' + el.clientWidth + '/' + el.scrollWidth);
        const small = [...new Set(relevant.filter(el =>
            el.matches('button,summary,a[href],select,input:not([type=radio],[type=checkbox])') &&
            (el.getBoundingClientRect().height < 43.5 || el.getBoundingClientRect().width < 43.5))
            .map(el => name(el) + ':' + Math.round(el.getBoundingClientRect().width) + 'x' +
                Math.round(el.getBoundingClientRect().height)))];
        function contrast(selector) {
            const el = document.querySelector(selector);
            if (!el || !canSee(el)) return null;
            const rgb = css => css.match(/[0-9.]+/g).map(Number);
            const light = color => color.slice(0,3).reduce((a,c,i) => {
                c = c / 255;
                return a + [0.2126,0.7152,0.0722][i] * (c <= .04045 ? c/12.92 : ((c+.055)/1.055)**2.4);
            },0);
            let bg = [255,255,255];
            for(let curr = el;curr;curr = curr.parentElement) {
                const value = rgb(getComputedStyle(curr).backgroundColor);
                if(value.length === 3 || value[3] === 1) {bg = value; break;}
            }
            const a = light(rgb(getComputedStyle(el).color)), b = light(bg);
            return +((Math.max(a,b)+.05)/(Math.min(a,b)+.05)).toFixed(2);
        }
        const bounds = {};
        for(const selector of ['#locationQuery','#warningBanner','#heroWeatherTemperature','#heroEssentials','#hourlyTrack','.hourly-item strong','#mobileWeatherNav']) {
            const element = document.querySelector(selector);
            if(element && canSee(element)) {
                const rect = element.getBoundingClientRect();
                bounds[selector] = [Math.round(rect.top + scrollY),Math.round(rect.bottom + scrollY)];
            }
        }
        return {width: innerWidth, doc: document.documentElement.scrollWidth, height: innerHeight,
            theme: document.body.dataset.theme, overflow, small, bounds,
            scoreContrast: contrast('#weatherDecisionDetail'), ctaContrast: contrast('#openSubscribeMobile'),
            font: document.fonts.check('500 16px "Pretendard Variable"','한눈에')} ;
    });
    const label = data.width + '/' + data.theme + '/' + stage;
    if (data.doc > data.width || data.overflow.length) problems.add(label + ' overflow ' + data.overflow.join(','));
    for(const key of ['scoreContrast','ctaContrast']) {
        if (data[key] != null && data[key] < 4.5) problems.add(label + ' ' + key + ' ' + data[key]);
    }
    if (checkAxe) {
        data.axe = await page.evaluate(async () => {
            const results = await window.axe.run(document, {
                runOnly: {type:'tag',values:['wcag2a','wcag2aa','wcag21a','wcag21aa','wcag22aa']},
                resultTypes:['violations']
            });
            return results.violations.map(v=>({id:v.id, nodes:v.nodes.map(n=>n.target.join(' ')),
                example:v.nodes[0]?.failureSummary?.slice(0,245)}));
        });
        data.axe.forEach(v => problems.add(label + ' ' + v.id + ' ' + v.nodes.slice(0,8).join(',')));
    }
    summary.push({stage,...data});
    if (process.env.WEATHER_QA_OUT) fs.writeFileSync(path.join(process.env.WEATHER_QA_OUT,'layout.json'),JSON.stringify(summary,null,2));
    await assertWidth(page,label);
}
async function measure(browser, width, zoom = false) {
    const {context,page,errors} = await openPage(browser,width, zoom ? {deviceScaleFactor:2,viewport:{width:720,height:450}} : {});
    const axeWidth = [390,1440].includes(width);
    const label = zoom ? 'zoom200' : String(width);
    await page.addInitScript({content:axe.source});
    await page.goto(site+'/',{waitUntil:'domcontentloaded'});
    await page.evaluate(()=>document.fonts.ready);
    await assess(page,'initial',axeWidth);
    await capture(page,'initial-'+label);
    const first = await find(page,'대전 유성구');
    assert.match(await first.textContent(),/대전.*유성구/);
    await first.click();
    await ready(page);
    await page.evaluate(()=>window.scrollTo({top:0,behavior:'instant'}));
    await page.evaluate(()=>document.fonts.ready);
    for (const theme of ['light','dark']) {
        if(theme === 'dark') {
            await page.click('.weather-display-options summary');
            await page.click('#themeToggle');
            await page.waitForSelector('body[data-theme="dark"]');
            if (await page.locator('.weather-display-options').evaluate(el=>el.open)) await page.click('.weather-display-options summary');
            await page.evaluate(()=>window.scrollTo({top:0,behavior:'instant'}));
        }
        await assess(page,'forecast',axeWidth);
        await capture(page,'forecast-'+theme+'-'+label);
        if ([320,390,768,1440].includes(width)) await capture(page,'page-'+theme+'-'+label,{fullPage:true});
        await page.click('.secondary-insights summary');
        await assess(page,'details',axeWidth);
        await page.click('.secondary-insights summary');
        await page.evaluate(()=>window.scrollTo({top:0,behavior:'instant'}));
        if (!zoom) {
            await page.click('.place-switcher summary');
            await page.click('.place-search-action');
            await page.waitForSelector('#weatherSearch[open]');
            await assess(page,'search',width===390);
            if(theme==='dark') await capture(page,'search-'+label);
            await page.keyboard.press('Escape');
            await page.waitForSelector('#weatherSearch',{state:'hidden'});
        }
    }
    await page.click('#previewBriefing');
    await page.waitForFunction(()=>document.querySelector('#briefingPreviewTemp').textContent.includes('°'));
    await assess(page,'preview',axeWidth);
    if(!zoom) await capture(page,'preview-dark-'+label);
    await page.keyboard.press('Escape');
    await page.click('#startMail');
    await page.waitForSelector('#subscriptionIntro[open]');
    await assess(page,'intro',axeWidth);
    await page.keyboard.press('Escape');
    assert.deepEqual(errors,[]);
    await context.close();
    console.log('checked',label,summary.length,'states',problems.size,'issues');
}
launch(async browser=>{
    for (const width of widths) await measure(browser,width);
    await measure(browser,720,true);
    for (const item of problems) console.error(item);
    assert.equal(problems.size,0);
}).catch(error=>{console.error(error.stack);process.exitCode=1;});
