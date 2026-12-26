'use strict';

// Real expiry, no clock manipulation. The isolated test server must remain running for 15 minutes.
// Never aim this at another server, log the OTP or persist the mailbox.
const {site, assert} = require('./browser-helpers.cjs');
const {mailbox,readMail} = require('./mail-helpers.cjs');
const {setTimeout:wait} = require('node:timers/promises');
const owner = 'expiry-' + Date.now();
const email = owner + '@example.test';
const api = (path,body)=>fetch(site+'/api/users/'+path,{
    method:body?'POST':'DELETE',redirect:'error',signal:AbortSignal.timeout(20000),
    headers:{'content-type':'application/json','x-coders-user':owner},
    body: body ? JSON.stringify(body) : undefined
});
async function issue() {
    const before = (await mailbox()).length;
    const request = await api('email-verification/request',{email});
    assert.equal(request.status,202);
    const expires = Date.parse((await request.json()).expiresAtKst);
    const code = (await readMail(before)).match(/>\s*(\d{6})\s*</)?.[1];
    assert.ok(code,'No local OTP');
    return {expires, code};
}
async function run() {
    const challenge = await issue();
    assert.ok(challenge.expires>Date.now());
    console.log('Waiting for actual expiry at '+new Date(challenge.expires).toISOString()+'.');
    await wait(challenge.expires-Date.now()+2500);
    const attempt = await api('email-verification/confirm',{email,code:challenge.code});
    assert.equal(attempt.status,400);
    const fresh = await issue();
    const verified = await api('email-verification/confirm',{email,code:fresh.code});
    assert.equal(verified.status,200);
    console.log('Expired code rejected, fresh code verified.');
}
run().finally(async()=>{
    assert.equal((await api('me/verification')).status,204);
}).then(()=>console.log('PASS actual token expiry, replacement and deletion.'))
 .catch(e=>{console.error(e.name,e.stack.split('\n').find(s=>s.includes('expiry.cjs:')));process.exitCode=1;});
