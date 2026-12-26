'use strict';

// Runs against the local fixture only. Reserve several minutes for real Spring cron ticks.
// Run without other scenarios on a fresh fixture. Keep codes, recipient addresses and bodies out of logs.
const {assert, site, provider, launch, openPage, assertWidth, capture} = require('./browser-helpers.cjs');
const {readMail, mailbox} = require('./mail-helpers.cjs');
const {setTimeout: wait} = require('node:timers/promises');
const lostReply = process.argv.includes('--lost-reply');
const id = 'schedule-' + Date.now();
const email = id + '@example.test';
const kst = date => new Date(date + 9*3600000).toISOString().slice(11,16);
const nextTick = () => Math.ceil((Date.now()+17000)/60000)*60000;
const api = (method, endpoint, data) => fetch(site+'/api/users/'+endpoint,{
    redirect:'error', signal:AbortSignal.timeout(20000), method,
    headers:{'content-type':'application/json','x-coders-user':id},
    body:data == null ? undefined : JSON.stringify(data)
});
const scenario = query => fetch(provider+'/scenario?'+query,{method:'POST',redirect:'error'});
async function expect(method, endpoint, data, status=200) {
    const result = await api(method,endpoint,data);
    assert.equal(result.status,status,method+' '+endpoint+' returned '+result.status);
    return status===204 ? undefined : result.json();
}
const providerCount = async () => (await (await fetch(provider+'/inspection',{redirect:'error'})).json()).attempts.getVilageFcst || 0;
const attempts = async () => (await expect('GET','me/delivery')).recentAttempts.map(item=>item.status);
const code = async index => {
    const value = (await readMail(index)).match(/>\s*(\d{6})\s*</)?.[1];
    assert.ok(value,'Missing code');
    return value;
};
async function waitForHistory(expected, deadline) {
    while (Date.now()<deadline) {
        const states = await attempts();
        if(states.length >= expected.length) {
            assert.deepEqual(states,expected);
            return;
        }
        await wait(1300);
    }
    throw Error('No expected delivery states: '+expected.join(','));
}
// The mail may be delivered even when the SMTP acknowledgement is lost.
// Only open the known local URL. Do not print the link on a navigation failure.
async function unsubscribeFromLetter(due) {
    const letter = await readMail(3);
    const href = letter.match(/href="([^"]+\/api\/users\/unsubscribe\?token=[^"]+)"/)?.[1];
    assert.ok(href?.startsWith(site+'/api/users/unsubscribe?token='),'Expected the local mail link');
    let step = 'open';
    try {
        await launch(async browser => {
            const {page,context,errors} = await openPage(browser,320,{colorScheme:'dark'});
            await context.route('**/*',route=>{
                const request=route.request();
                const url=new URL(request.url());
                const ok=url.origin===site && (
                    (request.method()==='GET' && url.pathname==='/api/users/unsubscribe') ||
                    (request.method()==='POST' && url.pathname==='/api/users/unsubscribe/confirm'));
                return ok ? route.continue() : route.abort();
            });
            const response = await page.goto(href);
            assert.equal(response.status(),200);
            assert.match(response.headers()['cache-control'],/no-store/);
            assert.equal(response.headers()['referrer-policy'],'no-referrer');
            await assertWidth(page,'Unsubscribe');
            await capture(page,'letter-cancel-320');
            step = 'link preview preserves the schedule';
            assert.equal(Date.parse((await expect('GET','me/delivery')).nextScheduledAt),due);
            step = 'explicit confirmation';
            await page.getByRole('button',{name:'수신 해지하기'}).click();
            await page.getByRole('heading',{name:'수신을 해지했어요.'}).waitFor({timeout:7000});
            await assertWidth(page,'Unsubscribed');
            await capture(page,'letter-cancelled-320');
            assert.deepEqual(errors,[]);
            await context.close();
        });
    } catch {
        throw Error('Local unsubscribe link failed at step: '+step);
    }
    console.log('A guest link visit kept the schedule. Explicit POST confirmed cancellation.');
}
async function run() {
    await scenario('reset=1');
    const challenge = 'email-verification/request';
    const confirm = 'email-verification/confirm';
    const started = Date.now();
    const first = await expect('POST',challenge,{email},202);
    assert.ok(first.expiresAtKst.endsWith('+09:00'));
    const issued = Date.parse(first.expiresAtKst) - 15*60000;
    assert.ok(issued >= started - 1000 && issued <= Date.now()+1000, 'Expected a 15-minute code lifetime');
    const firstCode = await code(0);
    const rejected = await api('POST',challenge,{email});
    assert.equal(rejected.status,429);
    const seconds = Number(rejected.headers.get('retry-after'));
    assert.ok(seconds>0 && seconds<=30);
    console.log('Cooldown reported. Waiting for one real resend interval.');
    await wait((seconds+1)*1000);
    await expect('POST',challenge,{email},202);
    const newCode = await code(1);
    if (firstCode!==newCode) await expect('POST',confirm,{email,code:firstCode},400);
    await expect('POST',confirm,{email,code:newCode});
    const params = {name:'예약검증',email,verificationCode:newCode,nx:60,ny:127,
        locationName:'서울특별시 중구',morningTime:kst(Date.now()+30*60000),privacyConsent:true};
    const responses = await Promise.all([api('POST','subscribe',params),api('POST','subscribe',params)]);
    const statuses = responses.map(r=>r.status).sort();
    assert.ok(statuses[0]===201 && [400,403,409].includes(statuses[1]),'Subscribe responses: '+statuses.join(','));
    await waitForHistory(['SUCCESS'],Date.now()+30000);
    assert.equal((await mailbox()).length,3);
    console.log('Previous code invalid, one new subscription and one welcome mail.',statuses);
    // Switch to an uncached grid after the welcome delivery so forecast failure has no fallback.
    await expect('PATCH','location',{email,nx:lostReply ? 54 : 55,ny:124,locationName:'인천광역시 중구'});
    const due = nextTick();
    await expect('PATCH','me/notifications',{morningEnabled:true,morningTime:kst(due)});
    const overview = await expect('GET','me/delivery');
    assert.equal(overview.timezone,'Asia/Seoul');
    assert.equal(Date.parse(overview.nextScheduledAt),due);
    assert.ok(overview.nextScheduledAt.endsWith('+09:00'));
    const welcome = overview.recentAttempts[0].sentAt;
    assert.ok(welcome.endsWith('+09:00') && Date.parse(welcome) >= started-1000 && Date.parse(welcome) <= Date.now()+1000);
    console.log('Scheduled for '+kst(due)+' KST. Interrupting local forecast before preparation.');
    await wait(Math.max(1,due-Date.now()-5000));
    const before = await providerCount();
    await scenario('fail=getVilageFcst');
    await wait(Math.max(1,due-Date.now()));
    // A recoverable failure must stay unclaimed and out of final delivery history.
    await wait(Math.max(1,due+14500-Date.now()));
    assert.ok(await providerCount() > before, 'No actual forecast preparation attempted.');
    assert.deepEqual(await attempts(),['SUCCESS']);
    assert.equal((await mailbox()).length,3);
    await scenario(lostReply ? 'mode=lost-reply' : '');
    const expected = [lostReply ? 'UNKNOWN' : 'SUCCESS', 'SUCCESS'];
    console.log('Failed forecast preparation left the slot unclaimed. Checking recovery on the next minute.');
    await wait(Math.max(1,due+60000-Date.now()));
    await waitForHistory(expected,due+103000);
    const retried = (await expect('GET','me/delivery')).recentAttempts[0].sentAt;
    assert.ok(retried.endsWith('+09:00') && Date.parse(retried) >= due+59000 && Date.parse(retried) <= Date.now()+1000);
    await scenario('');
    console.log('The server recorded',expected[0],'after accepting the retry.');
    assert.equal((await mailbox()).length,4);
    assert.ok((await readMail(3)).includes('인천광역시'));
    // Allow one more recovery scan with the subscription enabled, then cancel a different slot.
    await wait(Math.max(1,due+125000-Date.now()));
    assert.equal((await mailbox()).length,4);
    const blocked = nextTick();
    await expect('PATCH','me/notifications',{eveningEnabled:true,eveningTime:kst(blocked)});
    assert.equal(Date.parse((await expect('GET','me/delivery')).nextScheduledAt),blocked);
    if (lostReply) await unsubscribeFromLetter(blocked);
    else await expect('DELETE','me/subscription');
    assert.equal((await expect('GET','me/delivery')).nextScheduledAt,null);
    console.log('One recovery only. Waiting for the cancelled '+kst(blocked)+' KST slot.');
    await wait(Math.max(1,blocked+12000-Date.now()));
    assert.equal((await mailbox()).length,4);
    assert.deepEqual(await attempts(),expected);
}
run().finally(async()=>{
    await scenario('');
    await expect('DELETE','me/data',undefined,204);
    await expect('GET','me',undefined,204);
}).then(()=>console.log('PASS live scheduler, retry, cancellation and deletion (loopback only)'))
  .catch(e=>{ console.error(e.message.slice(0,240),e.stack.split('\n').find(s=>s.includes('scheduled.cjs:')));process.exitCode=1; });
