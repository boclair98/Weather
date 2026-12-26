'use strict';

// These test messages never leave the local fixture. Do not log message bodies or codes.
const {provider} = require('./browser-helpers.cjs');
const mailbox = async () => (await (await fetch(provider + '/inspection',{redirect:'error'})).json()).mailbox;
async function readMail(index) {
    const start = Date.now();
    while (Date.now() - start < 25000) {
        const message = (await mailbox())[index];
        if (message) {
            const bodies = message.split(/\n--[^\n]+\n/).filter(s => /Content-Type:\s*text\/(plain|html)/i.test(s));
            return bodies.map(part => {
                const [headers,...rest] = part.split('\n\n');
                const content = rest.join('\n\n');
                if (/base64/i.test(headers)) return Buffer.from(content,'base64').toString('utf8');
                if (/quoted-printable/i.test(headers)) return Buffer.from(content.replace(/=\n/g,'')
                    .replace(/=([\da-f]{2})/gi,(_,c)=> String.fromCharCode(parseInt(c,16))), 'latin1').toString('utf8');
                return content;
            }).join('\n');
        }
        await new Promise(resolve => setTimeout(resolve,200));
    }
    throw Error('Mock SMTP did not receive local message ' + index);
}

module.exports = {mailbox,readMail};
