'use strict';

// Use Chromium's actual tab zoom, with a disposable browser profile and a permission-free test extension.
const {chromium} = require('playwright-core');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const {site, assert, ready, find, assertWidth} = require('./browser-helpers.cjs');

async function verifyZoom() {
    const extension = fs.mkdtempSync(path.join(os.tmpdir(), 'weather-zoom-'));
    const manifest = path.join(extension, 'manifest.json');
    const worker = path.join(extension, 'zoom.js');
    let context;
    try {
        fs.writeFileSync(manifest, JSON.stringify({
            name:'Local tab zoom test', version:'1.0', manifest_version:3, background:{service_worker:'zoom.js'}
        }));
        fs.writeFileSync(worker,'chrome.runtime.onInstalled.addListener(() => {});');
        context = await chromium.launchPersistentContext('', {
            channel:'chromium', headless:true, locale:'ko-KR', timezoneId:'Asia/Seoul',
            viewport:null, reducedMotion:'reduce', args:[
                '--disable-gpu','--window-size=1440,900','--force-device-scale-factor=1',
                '--disable-extensions-except='+extension, '--load-extension='+extension
            ]
        });
        const background = context.serviceWorkers()[0] || await context.waitForEvent('serviceworker',{timeout:12000});
        const page = context.pages()[0] || await context.newPage();
        const errors = [];
        page.on('pageerror', e=>errors.push(e.name));
        await context.route('**/*', route=>new URL(route.request().url()).origin === site ? route.continue() : route.abort());
        await page.goto(site,{waitUntil:'domcontentloaded'});
        const measure = () => page.evaluate(()=>({width:innerWidth,height:innerHeight,dpr:devicePixelRatio}));
        const before = await measure();
        const zoom = await background.evaluate(async () => {
            const [current] = await chrome.tabs.query({active:true, lastFocusedWindow:true});
            await chrome.tabs.setZoom(current.id,2);
            return chrome.tabs.getZoom(current.id);
        });
        assert.equal(zoom,2);
        await page.waitForFunction(w=>Math.abs(innerWidth-w/2)<2,before.width,{timeout:10000});
        const after = await measure();
        console.log({before, after, zoom});
        assert.ok(Math.abs(after.dpr/before.dpr-2)<0.05);
        // Playwright's default clip in a real zoomed tab can use CSS pixels as
        // physical pixels. Ask Chromium for the visible surface, without a clip.
        const cdp = await context.newCDPSession(page);
        const capture = async name => {
            const output = process.env.WEATHER_QA_OUT;
            if (!output) return;
            const {data} = await cdp.send('Page.captureScreenshot',{
                format:'png',fromSurface:true,captureBeyondViewport:false
            });
            const png = Buffer.from(data,'base64');
            assert.ok(Math.abs(png.readUInt32BE(16) - after.width * after.dpr) < 3,'Capture width');
            assert.ok(Math.abs(png.readUInt32BE(20) - after.height * after.dpr) < 3,'Capture height');
            fs.mkdirSync(output, {recursive:true});
            fs.writeFileSync(path.join(output,name+'.png'),png);
        };
        await assertWidth(page,'zoomed search');
        await (await find(page,'대전 유성구')).click();
        await ready(page);
        await assertWidth(page,'zoomed weather');
        await capture('zoom-actual-weather');
        await page.click('#previewBriefing');
        await page.waitForSelector('#briefingPreviewDialog[aria-busy="false"]');
        await assertWidth(page,'zoomed email');
        await capture('zoom-actual-preview');
        await page.keyboard.press('Escape');
        await page.waitForFunction(()=>document.activeElement?.id==='previewBriefing');
        await page.click('#compareWeather');
        await page.waitForSelector('#weatherCompareDialog[open]');
        await assertWidth(page,'zoomed comparison');
        await capture('zoom-actual-compare');
        await page.keyboard.press('Escape');
        await page.click('.advanced-tools summary');
        await page.fill('#routeOrigin','중앙역');
        await page.click('#findOrigin');
        await page.waitForSelector('#locationResults button:nth-child(2)');
        await assertWidth(page,'zoomed route');
        await capture('zoom-actual-route');
        await page.keyboard.press('Escape');
        await page.waitForFunction(()=>document.activeElement?.id==='findOrigin');
        assert.deepEqual(errors,[]);
        console.log('PASS 200% tab zoom, forecast, preview, comparison and location dialog');
    } finally {
        if (context) await context.close();
        fs.rmSync(worker,{force:true});
        fs.rmSync(manifest,{force:true});
        fs.rmdirSync(extension);
    }
}

verifyZoom().catch(e=>{console.error(e.message.slice(0,400),e.stack.split('\n').find(s=>s.includes('zoom.cjs:')));process.exitCode=1;});
