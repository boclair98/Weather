'use strict';

// Only exercise the loopback fixture with a reserved .test address. Never follow a live login or mail link.
const {assert, site, provider, capture, viewport, ready, find, assertWidth, openPage, launch} = require('./browser-helpers.cjs');
const email = 'weather-' + Date.now() + '@mail.example.test';
const user = 'qa-owner-' + Date.now();
const {mailbox,readMail} = require('./mail-helpers.cjs');
const axe = require('axe-core');
const problems = [];
async function checkPage(page,stage) {
    await assertWidth(page,stage);
    const checks = await page.evaluate(async () => {
            const results = await window.axe.run(document, {
                runOnly: {type:'tag',values:['wcag2a','wcag2aa','wcag21a','wcag21aa','wcag22aa']},
                resultTypes:['violations']
            });
            return results.violations.map(v=>({id:v.id, nodes:v.nodes.map(n=>n.target.join(' ')),
                example:v.nodes[0]?.failureSummary?.slice(0,245)}));
        });
    for (const {id,nodes} of checks) problems.push([stage,id,nodes]);
}
let step;
async function exercise(browser) {
    const width = Number(process.argv[2]) || 390;
    const dark = process.argv.includes('--dark');
    const {page, context, errors} = await openPage(browser,width, {
        colorScheme:dark?'dark':'light'
    });
    await page.addInitScript({content:axe.source});
    if (dark) await page.addInitScript(()=>localStorage.setItem('weather-preferences',JSON.stringify({themeMode:'dark'})));
    const log = name => {step=name; console.log(name);};
    const text = id => page.locator('#'+id).textContent();
    const visible = id => page.locator('#'+id).isVisible();
    let loggedIn = false;
    let account = user;
    let dropReceipt = process.argv.includes('--lost-reply');
    let failRead = false;
    let holdUpdate;
    const statuses = [];
    await context.route('**/*',async route=>{
        const request = route.request();
        if (new URL(request.url()).origin !== site) return route.abort();
        if (!loggedIn) return route.continue();
        const headers = {...request.headers(),'x-coders-user':account};
        const pathname = new URL(request.url()).pathname;
        if (failRead && pathname === '/api/users/me') {
            return route.fulfill({status:503,json:{message:'조회 지연'}});
        }
        if (dropReceipt && pathname.endsWith('/email-verification/request')) {
            dropReceipt = false;
            const response = await route.fetch({headers});
            assert.equal(response.status(),202);
            return route.abort('failed');
        }
        if (holdUpdate && pathname.endsWith('/me/pause')) {
            const response = await route.fetch({headers});
            await holdUpdate;
            return route.fulfill({response});
        }
        return route.continue({headers});
    });
    page.on('response', r => {
        const resource = new URL(r.url()).pathname;
        if (resource.startsWith('/api/users/')) statuses.push([resource,r.status()]);
    });
    page.on('dialog',d=>d.accept());
    // Keep personal fields, verification codes, credentials and message contents out of snapshots and console output.
    await fetch(provider + '/scenario?reset=1',{method:'POST', redirect:'error'});
    log('Anonymous preview and local login return');
    await page.goto(site, {waitUntil:'domcontentloaded'});
    await (await find(page,'대전 유성구')).click();
    await ready(page);
    await page.click('#previewBriefing');
    await page.waitForSelector('#briefingPreviewDialog[aria-busy="false"]');
    assert.ok((await text('briefingPreviewTitle')).includes('유성구'));
    assert.equal(await visible('retryPreview'),false);
    const preview = {temp:await text('briefingPreviewTemp'), condition:await text('briefingPreviewDecisionDetail'), rain:await text('briefingPreviewRain')};
    assert.ok(preview.temp.length > 2 && preview.condition.includes('°'));
    await assertWidth(page,'preview');
    await capture(page,'mail-preview');
    await page.click('#subscribePreview');
    await page.waitForSelector('#subscriptionIntro[open]');
    await assertWidth(page,'intro');
    await capture(page,'intro');
    const login = page.locator('#subscriptionIntro .subscription-login-action');
    await login.evaluate((item, value)=>item.href = value, site + '/?qa-return=1');
    loggedIn = true;
    await Promise.all([page.waitForURL('**/?qa-return=1'), login.click()]);
    await page.waitForSelector('#subscribeForm');
    assert.equal(await page.locator('body').getAttribute('data-theme'),dark?'dark':'light');
    assert.ok((await text('subscriptionPlace')).includes('유성구'));
    await checkPage(page,'form');
    await capture(page,'empty-subscription');
    log('Local verification code, 30s resend guard and session restoration');
    await page.click('.verification-notice summary');
    await checkPage(page, 'data notice');
    await page.click('.verification-notice summary');
    await page.fill('#email',email);
    await page.click('#requestEmailVerification');
    if (process.argv.includes('--lost-reply')) {
        await page.waitForFunction(()=>document.querySelector('#emailVerificationStatus').textContent.includes('유효한 인증'));
        assert.equal(await page.isEnabled('#emailVerificationCode'),true);
    } else {
        await page.waitForFunction(()=>document.querySelector('#requestEmailVerification').textContent.includes('초 후'));
        assert.equal(await page.isDisabled('#requestEmailVerification'),true);
    }
    const code = (await readMail(0)).match(/>\s*(\d{6})\s*</)?.[1];
    assert.ok(code,'No six-digit code in the mock message');
    const privateDraft = await page.evaluate(() => {
        const draft = JSON.parse(sessionStorage.getItem('weather-subscription-draft'));
        return ['email','name','verificationCode','verificationToken','privacyConsent'].some(k => k in draft);
    });
    assert.equal(privateDraft, false);
    log('Switching accounts in the same tab never exposes another pending address');
    account = user + '-other';
    const blank = page.waitForResponse(r => r.url().endsWith('/api/users/me/verification'));
    await page.reload({waitUntil:'domcontentloaded'});
    const noPending = await blank;
    assert.equal(noPending.status(),204);
    assert.match(noPending.headers()['cache-control'],/no-store/);
    await page.waitForFunction(()=>document.querySelector('#emailVerificationStatus').textContent.includes('이어'));
    assert.equal(await page.inputValue('#email'),'');
    assert.equal(await page.inputValue('#name'),'');
    assert.equal(await visible('emailVerificationCode'),false);
    account = user;
    await page.reload({waitUntil:'domcontentloaded'});
    await page.waitForSelector('#emailVerificationCode');
    assert.ok((await page.inputValue('#email')) === email);
    await checkPage(page,'verification');
    await page.fill('#emailVerificationCode',code);
    await page.click('#confirmEmailVerification');
    await page.waitForSelector('#submitButton:enabled');
    await page.waitForFunction(()=>document.activeElement?.id === "name");
    await page.fill('#name','날씨검증');
    await page.click('#submitButton');
    assert.ok((await text('subscriptionResult')).includes('동의'));
    await page.check('#privacyConsent');
    await page.click('.subscription-options > summary');
    await page.check('#afternoonEnabled');
    await page.check('#eveningEnabled');
    await page.check('#smartAlertEnabled');
    await page.fill('#morningTime','07:25');
    const original = await page.inputValue('#afternoonTime');
    await page.fill('#afternoonTime','07:25');
    await page.click('#submitButton');
    await page.waitForSelector('#afternoonTime[aria-invalid="true"]');
    assert.equal(await page.evaluate(()=>document.activeElement.id),'afternoonTime');
    assert.equal(await visible('confirmSubscription'),false);
    await page.fill('#afternoonTime',original);
    assert.equal(await page.getAttribute('#afternoonTime','aria-invalid'),null);
    log('Confirmation, correction, one stored subscription and one welcome message');
    await page.click('#submitButton');
    await page.waitForSelector('#confirmSubscription[open]');
    await checkPage(page,'confirmation');
    const fields = await text('subscriptionReview');
    assert.ok([email,'유성구','한국 시간','아침 07:25','점심','저녁','특보'].every(s=>fields.includes(s)));
    await page.click('#editSubscription');
    assert.equal(await visible('confirmSubscription'),false);
    await page.click('#submitButton');
    await page.click('#finishSubscription');
    await page.waitForSelector('#managerControls[data-status="active"]');
    assert.ok((await text('managerSummary')).includes('수신 중'));
    assert.equal(await page.evaluate(()=>sessionStorage.getItem('weather-subscription-draft')),null);
    assert.equal(await text('subscriptionReview'), '');
    const welcome = await readMail(1);
    assert.ok(welcome.includes('유성구') && welcome.includes('한파') && welcome.includes('unsubscribe'));
    const normalize = value=>value.replace(/<[^>]+>/g,'').replace(/\s/g,'').replace(/&nbsp;/g,'');
    assert.ok(normalize(welcome).includes(normalize(preview.temp)), 'Preview and test mail temperatures differ');
    await checkPage(page,'manager');
    assert.ok(welcome.includes('#forecast?location=') && welcome.includes('#manage-subscription'));
    const sibling = await context.newPage();
    await sibling.goto(site+'/#manage-subscription');
    await sibling.waitForSelector('.manager-drawer[open] #managerControls');
    await ready(sibling);
    assert.ok((await sibling.textContent('#heroWeatherLocation')).includes('유성구'));
    assert.ok(!await sibling.locator('#retrySubscription').isVisible());
    await sibling.close();
    await page.fill('#manageMorningTime',await page.inputValue('#manageAfternoonTime'));
    await page.click('#saveNotifications');
    await page.waitForSelector('#manageAfternoonTime[aria-invalid="true"]');
    assert.equal(await page.evaluate(()=>document.activeElement.id),'manageAfternoonTime');
    await page.fill('#manageMorningTime','07:40');
    const [settings,overview] = await Promise.all([
        page.waitForResponse(r=>r.url().includes('/me/notifications') && r.request().method()==='PATCH'),
        page.waitForResponse(r=>r.url().includes('/me/delivery')),
        page.click('#saveNotifications')
    ]);
    assert.equal(settings.status(),200);
    assert.equal(overview.status(),200);
    const saved = await settings.json();
    assert.equal(saved.morningTime,'07:40');
    const upcoming = (await overview.json()).nextScheduledAt;
    const now = new Date(Date.now()+9*3600000).toISOString().slice(11,16);
    const times = [saved.morningTime,saved.afternoonTime,saved.eveningTime].sort();
    assert.ok(upcoming.includes('T'+(times.find(time=>time>now)||times[0])) && upcoming.endsWith('+09:00'));
    await page.waitForFunction(()=>document.querySelector('#managerResult').classList.contains('ok'));
    log('Pause, resume, change location, cancel and delete');
    failRead = true;
    let release;
    holdUpdate = new Promise(resolve=>{release=resolve;});
    await page.click('#pauseSubscription');
    await page.waitForSelector('#deletePersonalData:disabled');
    assert.equal(await page.isDisabled('#saveNotifications'),true);
    release();
    holdUpdate = null;
    await page.waitForFunction(()=>document.querySelector('#managerSummary').textContent.includes('일시정지'));
    await page.waitForSelector('#retrySubscription:enabled');
    assert.match(await text('managerResult'),/일시정지.*다시 확인/);
    failRead = false;
    await page.click('#retrySubscription');
    await page.waitForSelector('#managerControls[aria-busy="false"]');
    await page.click('#pauseSubscription');
    await page.waitForFunction(()=>document.querySelector('#managerSummary').textContent.includes('수신 중'));
    await page.click('.place-switcher summary');
    await page.click('.place-search-action');
    await (await find(page, '서울 강남구')).click();
    await ready(page);
    await page.click('#updateLocation');
    await page.waitForFunction(()=>document.querySelector('#managerSummary').textContent.includes('강남구'));
    await page.click('#cancelSubscription');
    await page.waitForSelector('#managerControls[data-status="stopped"]');
    assert.ok((await text('managerSummary')).includes('해지됨'));
    await checkPage(page,'cancelled');
    assert.equal(await visible('pauseSubscription'),false);
    await page.click('#deletePersonalData');
    await page.waitForFunction(()=>document.querySelector('#managerSummary').textContent.includes('등록된 구독 없음'));
    assert.equal(await page.inputValue('#email'),'');
    assert.equal(await page.inputValue('#name'),'');
    assert.equal((await mailbox()).length,2);
    assert.ok(statuses.some(([p,s])=>p==='/api/users/me' && s===204));
    const own = await page.evaluate(async()=> (await fetch('/api/users/me',{cache:'no-store'})).status);
    assert.equal(own,204);
    assert.equal(statuses.filter(([p,s])=>p.endsWith('/subscribe')&&s===201).length,1);
    assert.deepEqual(errors,[]);
    assert.deepEqual(problems,[],JSON.stringify(problems));
    console.log('PASS browser + Spring MVC + isolated DB + mock SMTP');
    await context.close();
}
launch(exercise).catch(e=>{
    console.error('Failure in '+step+' · '+ e.name + ' · '+ e.message.split('\n')[0].slice(0,140),e.stack.split('\n').find(s=>s.includes('subscription.cjs:')));
    process.exitCode=1;
});
