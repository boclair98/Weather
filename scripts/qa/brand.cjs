'use strict';

// Optional asset regeneration. Set WEATHER_QA_FONT to the upstream Pretendard Variable 1.3.9 WOFF2.
const {launch, assert} = require('./browser-helpers.cjs');
const fs = require('node:fs');
const path = require('node:path');
const assets = path.join(__dirname,'../../src/main/resources/static');
const css = 'html,body{padding:0;margin:0}*{box-sizing:border-box}';
const brand = fs.readFileSync(path.join(assets,'favicon.svg'),'utf8');
const card = kind => brand.replace('rx="16"',kind === 'maskable' ? 'rx="0"' : 'rx="14"')
    .replace('<circle',kind === 'maskable' ? '<g transform="translate(7 7) scale(.78)"><circle' : '<g><circle')
    .replace('</svg>','</g></svg>');
launch(async browser=>{
    const page = await browser.newPage({deviceScaleFactor:1});
    const render = async (filename,width,height,content) => {
        await page.setViewportSize({width,height});
        await page.setContent('<!doctype html><html lang="ko"><meta charset="utf-8"><style>'+css+'</style><body>'+content+'</body></html>');
        await page.evaluate(()=>document.fonts.ready);
        assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth),width);
        await page.screenshot({path:path.join(assets,filename),omitBackground:true});
    };
    const font = fs.readFileSync(process.env.WEATHER_QA_FONT);
    assert.equal(font.toString('ascii',0,4),'wOF2');
    const sun = fs.readFileSync(path.join(assets,'../templates/index.html'),'utf8')
        .match(/<svg class="search-weather-art".*?<\/svg>/)[0];
    await render('weather-share.png',1200,630,`
        <style>
        @font-face {font-family: Weather; font-weight: 45 920; src: url(data:font/woff2;base64,${font.toString('base64')}) format('woff2')}
        body{background:#e7f5ff;color:#142c42;position:relative;font:500 32px/1.5 Weather;letter-spacing:-.02em;padding:115px 88px}
        .logo{display:flex;gap:18px;align-items:center;font-size:42px;font-weight:720}
        .logo svg{width:60px;height:60px}
        .search-weather-art{position:absolute;width:392px;right:54px;top:192px}
        h1{margin:48px 0 28px;font-size:78px;line-height:1.24;font-weight:750;letter-spacing:-.035em}
        h1 span{color:#075e9b}
        p{margin:0;color:#36566f}
        </style>
        <div class="logo">${brand}날씨한편</div>${sun}
        <h1>우리 동네 날씨와<br><span>오늘의 외출 준비</span></h1>
        <p>현재 기온 · 비와 눈이 오는 시간 · 옷차림 · 기상특보</p>`);
    assert.ok(await page.evaluate(()=>[...document.fonts].every(f=>f.status==='loaded')));
    for(const size of [192,512]) await render('weather-icon-'+size+'.png',size,size,card('any'));
    await render('weather-icon-maskable.png',512,512,card('maskable'));
    console.log('Preview card 1200x630, two standalone icons and maskable 512x512 complete.');
}).catch(e=>{console.error(e.message);process.exitCode=1;});
