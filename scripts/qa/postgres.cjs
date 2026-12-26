'use strict';

// Opt-in integration helper. Always creates an empty, private cluster under the
// OS temporary directory. No existing data directory or remote DSN is accepted.
const {spawnSync} = require('node:child_process');
const {randomBytes} = require('node:crypto');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const assert = require('node:assert/strict');

function checkPackagedGuard(tmp, env, config, applicationJar) {
    const run = (command, args, extra = {}) => {
        const filename = command + (process.platform === 'win32' ? '.exe' : '');
        const file = env.JAVA_HOME ? path.join(env.JAVA_HOME,'bin',filename) : filename;
        const child = spawnSync(file,args,{cwd:tmp,env:{...env,...extra},windowsHide:true,timeout:120000,encoding:'utf8'});
        if (child.status !== 0) {
            const details = (child.error?.code || child.stderr || child.stdout || 'timeout').toString();
            throw Error('Isolated guard probe failed: '+details.replaceAll(config.password,'***').replaceAll(tmp,'[temp]').slice(-650));
        }
    };
    run('jar',['--extract','--file',applicationJar,'BOOT-INF/classes','BOOT-INF/lib']);
    const classpath = ['BOOT-INF/classes','BOOT-INF/lib/*'].join(path.delimiter);
    run('java',['-Xmx128m','-XX:TieredStopAtLevel=1','-XX:ActiveProcessorCount=2','-Dfile.encoding=UTF-8',
        '-cp',classpath,path.join(__dirname,'PostgresGuardProbe.java'),String(config.port)],
        {WEATHER_QA_TEMP_PASSWORD:config.password});
    console.log('Packaged V3 guard: competing INSERT blocked, allowed after Flyway commit.');
}

async function startDatabase(port, env, applicationJar) {
    const {Client} = require('pg');
    const bin = process.env.WEATHER_QA_PG_BIN;
    if (!bin || !path.isAbsolute(bin)) throw Error('Set WEATHER_QA_PG_BIN to a local PostgreSQL binary directory.');
    const tmp = fs.mkdtempSync(path.join(os.tmpdir(), 'weather-qa-pg-'));
    const data = path.join(tmp,'cluster');
    const pwFile = path.join(tmp,'initial-password');
    const config = {
        user:'weather_test', password:randomBytes(36).toString('hex'), host:'127.0.0.1',
        database:'postgres', port, connectionTimeoutMillis:8000
    };
    function exec(name, args) {
        const command = path.join(bin,name + (process.platform === 'win32' ? '.exe' : ''));
        const run = spawnSync(command, args, {cwd:tmp, env, windowsHide:true, timeout:90000, encoding:'utf8',
            // The server inherits pg_ctl file handles on Windows. Keep detached output in server.log only.
            stdio:name==='pg_ctl'?'ignore':'pipe'});
        if (run.status !== 0) throw Error(name + ' failed: ' +
            (run.error?.code || run.stderr || run.stdout || run.status).toString()
                .replaceAll(config.password,'***').replaceAll(tmp,'[temporary directory]').slice(-380));
    }
    fs.writeFileSync(pwFile,config.password+'\n',{mode:0o600,flag:'wx'});
    try {
        exec('initdb',['-D',data,'--no-locale','--encoding=UTF8','-U',config.user,
            '--auth=scram-sha-256','--pwfile='+pwFile]);
    } finally { fs.unlinkSync(pwFile); }
    exec('pg_ctl',['-D',data,'-l',path.join(tmp,'server.log'),'-w','-o',
        '-h 127.0.0.1 -p '+port+' -c shared_buffers=16MB -c max_connections=32','start']);
    let closed = false;
    function stop() {
        if (closed) return;
        exec('pg_ctl',['-D',data,'-w','-m','fast','stop']);
        closed = true;
        const absolute = fs.realpathSync(tmp);
        if (path.dirname(absolute) === fs.realpathSync(os.tmpdir()) && path.basename(absolute).startsWith('weather-qa-pg-')) {
            // pg_ctl -w can finish just before the last Windows directory handle is released.
            if (fs.existsSync(path.join(data, 'postmaster.pid'))) throw Error('Test server is still running.');
            fs.rmSync(absolute,{recursive:true,force:false,maxRetries:12,retryDelay:200});
        }
    }
    const client = new Client(config);
    try {
        await client.connect();
        assert.equal((await client.query("SELECT to_regclass('public.users') as users")).rows[0].users,null);
        const version = (await client.query('show server_version')).rows[0].server_version;
        const migrations = path.join(__dirname, '../../src/main/resources/db/migration');
        const files = fs.readdirSync(migrations);
        const apply = async n => client.query(fs.readFileSync(
            path.join(migrations,files.find(f=>f.startsWith('V'+n+'__'))),'utf8'));
        await client.query('BEGIN');
        await client.query('CREATE SCHEMA upgrade_only');
        await client.query('SET LOCAL search_path TO upgrade_only');
        for (let n=1;n<=6;n++) await apply(n);
        await client.query("INSERT INTO users(name,email,morning_time) VALUES('테스트','existing@example.test','07:19')");
        await client.query("INSERT INTO weather_mail_histories(user_email,location_name,period,status,sent_at) VALUES('existing@example.test','서울','MORNING','SUCCESS',now())");
        await client.query("INSERT INTO email_verification_challenges(owner_id,email,token_hash,expires_at,created_at) VALUES('old','existing@example.test','test-placeholder',now()+interval '10 minutes',now())");
        await apply(7);
        const preserved = (await client.query("SELECT count(*) AS n FROM users WHERE paused=false AND morning_time='07:19' AND row_version=0")).rows;
        assert.equal(preserved[0].n,'1');
        assert.equal((await client.query("SELECT count(*) AS n FROM weather_mail_histories WHERE status='SUCCESS' AND NOT delivery_uncertain")).rows[0].n,'1');
        assert.equal((await client.query("SELECT count(*) AS n FROM email_verification_challenges WHERE active_owner IS NULL")).rows[0].n,'1');
        await client.query('ROLLBACK');
        console.log('PostgreSQL '+version+': V6 to V7 retained account, schedule, history and existing verification.');
        await client.end();
        if (process.env.WEATHER_QA_PACKAGED) checkPackagedGuard(tmp,env,config,applicationJar);
    } catch (error) {
        await client.end().catch(()=>{});
        stop();
        throw error;
    }
    Object.assign(env,{
        SPRING_PROFILES_ACTIVE:'prod', DB_DRIVER:'org.postgresql.Driver',
        DB_URL:'jdbc:postgresql://127.0.0.1:'+port+'/postgres', DB_USERNAME:config.user, DB_PASSWORD:config.password,
        DB_POOL_MIN_IDLE:'1', DB_POOL_MAX_SIZE:'6', APP_RATE_LIMIT_DISTRIBUTED:'false',
        SPRING_THYMELEAF_CACHE: process.env.WEATHER_QA_PACKAGED ? 'true' : 'false'
    });
    return stop;
}
module.exports = {startDatabase};
