'use strict';

const assert = require('node:assert/strict');
const path = require('node:path');
const fs = require('node:fs');
const {chromium} = require('playwright-core');
const port = Number(process.env.WEATHER_QA_PORT || 18767);
const site = 'http://127.0.0.1:' + port;
const provider = 'http://127.0.0.1:' + (port + 1);
const captures = process.env.WEATHER_QA_OUT;
const viewport = width => ({width, height: ({320:740,360:800,390:844,430:932,768:1024,1024:768,1440:900,1920:1080})[width] || 900});
const ready = page => page.waitForFunction(() =>
    document.querySelector('#weatherPreview[aria-busy="false"]') &&
    document.querySelector('#warningBanner').dataset.status !== 'loading' &&
    document.querySelector('#hourlyTrack .hourly-item') &&
    !document.querySelector('#heroWeatherTemperature').textContent.includes('--')
);
async function find(page, query) {
    await page.fill('#locationQuery', query);
    await page.click('#searchLocation');
    const first = page.locator('#locationResults button').first();
    await first.waitFor();
    return first;
}
async function capture(page, name, options = {}) {
    if (!captures) return;
    fs.mkdirSync(captures,{recursive: true});
    await page.screenshot({path: path.join(captures, name + '.jpg'), type:'jpeg', quality:92, animations:'disabled', ...options});
}
async function assertWidth(page, message) {
    const result = await page.evaluate(() => {
        const dialogs = [...document.querySelectorAll('dialog[open]')];
        const overflow = dialogs.filter(d => d.scrollWidth > d.clientWidth + 1).map(d => d.id);
        return {width: innerWidth, document: document.documentElement.scrollWidth, overflow};
    });
    assert.ok(result.document <= result.width + 1 && !result.overflow.length, message + ' ' + JSON.stringify(result));
}
async function openPage(browser, width = 390, overrides = {}) {
    const context = await browser.newContext({
        viewport: viewport(width), locale:'ko-KR', timezoneId:'Asia/Seoul', reducedMotion:'reduce',
        serviceWorkers:'block', isMobile:width < 600, hasTouch:width < 600, ...overrides
    });
    const page = await context.newPage();
    page.setDefaultTimeout(25000);
    page.setDefaultNavigationTimeout(60000);
    const errors = [];
    page.on('pageerror', e => errors.push(e.name + ' ' + e.message.substring(0,100)));
    return {context, page, errors};
}
async function launch(test) {
    const browser = await chromium.launch({args: ['--disable-gpu','--renderer-process-limit=2']});
    try {
        await test(browser);
    } finally {
        await browser.close();
    }
}
module.exports = {assert,site,provider,capture,viewport,ready,find,assertWidth,openPage,launch};
