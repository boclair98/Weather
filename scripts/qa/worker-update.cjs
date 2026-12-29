'use strict';

// Exercise the real browser's install/activate lifecycle without touching any real origin.
const fs = require('node:fs');
const http = require('node:http');
const path = require('node:path');
const {assert,launch} = require('./browser-helpers.cjs');
const worker = fs.readFileSync(path.resolve(__dirname,'../../src/main/resources/static/service-worker-v18.js'),'utf8');
let phase = 1;
const failures = [];
const server = http.createServer((req,res)=>{
    const url = req.url.split('?')[0];
    res.setHeader('Cache-Control','no-store');
    if (url==='/sw.js') {
        res.setHeader('Content-Type','text/javascript');
        return res.end(worker.replace(/weather-shell-v\d+/g,'weather-shell-test-'+phase));
    }
    if ((phase===2 && url==='/weather-icon-maskable.png') || (phase===3 && url==='/weather.css')) {
        failures.push(phase);
        res.writeHead(503);
        return res.end();
    }
    res.setHeader('Content-Type',url.endsWith('.css')?'text/css':'text/html');
    res.end(url==='/offline.html' ? 'offline version '+phase : 'public asset');
});
async function check(browser) {
    await new Promise(resolve=>server.listen(0,'127.0.0.1',resolve));
    const origin='http://127.0.0.1:'+server.address().port;
    const context=await browser.newContext();
    const page=await context.newPage();
    await page.goto(origin);
    await page.evaluate(async()=>{
        await navigator.serviceWorker.register('/sw.js',{updateViaCache:'none'});
        await navigator.serviceWorker.ready;
    });
    await page.waitForFunction(()=>navigator.serviceWorker.controller);
    const update = async () => {
        const result = await page.evaluate(async()=>{
            const reg = await navigator.serviceWorker.getRegistration();
            const settled = new Promise(resolve=>reg.addEventListener('updatefound',()=>{
                const next = reg.installing;
                next.addEventListener('statechange',()=>{
                    if (['redundant','activated'].includes(next.state)) resolve(next.state);
                });
            },{once:true}));
            await reg.update();
            return Promise.race([settled,new Promise(resolve=>setTimeout(()=>resolve('timeout'),15000))]);
        });
        return result;
    };
    phase=2;
    assert.equal(await update(),'activated');
    phase=3;
    assert.equal(await update(),'redundant');
    assert.ok(failures.includes(2)&&failures.includes(3));
    await context.setOffline(true);
    const nav=await page.goto(origin+'/never-cached');
    assert.equal(nav.status(),200);
    assert.equal(await page.innerText('body'),'offline version 2');
    await context.setOffline(false);
    await page.goto(origin);
    phase=4;
    assert.equal(await update(),'activated');
    assert.deepEqual(await page.evaluate(()=>caches.keys()),['weather-shell-test-4']);
    await context.close();
    console.log('PASS optional failure, required failure, preserved offline navigation and recovery');
}
launch(check).catch(error=>{console.error(error.stack.slice(0,550));process.exitCode=1;}).finally(()=>server.close());
