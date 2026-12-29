// Loopback-only integration test. No production keys, accounts, provider calls or SMTP relay.
const http = require("node:http");
const net = require("node:net");
const fs = require("node:fs");
const path = require("node:path");
const {pathToFileURL} = require("node:url");
const {spawn} = require("node:child_process");
const root = path.resolve(__dirname,"../..");
const host = "127.0.0.1";
const port = Number(process.env.WEATHER_QA_PORT || 18767);
const provider = "http://" + host + ":" + (port + 1);
const first = process.argv.slice(2).find(value => !value.startsWith("--")) || fs.readdirSync(path.join(root,"build/libs")).find(f => f.endsWith(".jar") && !f.endsWith("-plain.jar"));
if (!first || !first.endsWith(".jar") || !fs.existsSync(path.resolve(root,"build/libs",first))) {
    throw new Error("Build the test JAR with bootJar first");
}
let attempts = {}, completed = {}, mailbox = [], failures = new Set(), delay = 0, mode = "", slow = "";
const two = n => String(n).padStart(2,"0");
const kst = offset => new Date(Date.now() + 9*3600000 + (offset || 0)*86400000).toISOString();
const day = offset => kst(offset).slice(0,10).replaceAll("-","");
const now = () => day(0) + kst().slice(11,13) + "00";
const api = item => ({response:{header:{resultCode:"00"},body:{pageNo:1,totalCount:item.length,items:{item}}}});
function hourly(nx, params) {
    let items = [];
    for(let d=0; d<=2; d++) for(let h=0; h<24; h++) {
        const cold = nx >= 65 || mode === "decimal";
        const snow = h === 18 && (mode === "decimal" ? nx < 65 : cold);
        const wet = !cold && h === 15;
        const values = {
            TMP:cold ? -11+Math.round(5*Math.sin((h-5)*Math.PI/12)): 18+Math.round(4*Math.sin((h-7)*Math.PI/12)),
            PTY:snow?3:wet?1:0, SKY:snow||wet?4:h<9?3:1, POP:snow?30:wet?80:h===17?20:10,
            REH:60, WSD:1.8
        };
        if (mode === "mixed-wind" && h===18) Object.assign(values,{PTY:1, POP:90, SKY:4, WSD:9});
        if (h===6 && (!["extremes","decimal"].includes(mode) || params.base_time==="0200")) values.TMN=cold?-16:14;
        if (h===15) values.TMX=cold?-6:22;
        for(const [category,value] of Object.entries(values)) {
            items.push({baseDate:params.base_date,baseTime:params.base_time,nx,ny:Number(params.ny),fcstDate:day(d),fcstTime:two(h)+"00",category,fcstValue:String(value)});
        }
    }
    return api(items);
}
function location(query, kind) {
    if (query === "중앙역" || query === "일부중앙역") {
        if (kind === "address.json") return query.startsWith("일부") ? {} : {documents:[]};
        return {documents:[
            {place_name:"중앙역",category_group_code:"SW8",address_name:"부산광역시 중구 중앙동",x:"129.036",y:"35.105"},
            {place_name:"중앙역",category_group_code:"SW8",address_name:"경기도 안산시 단원구",x:"126.839",y:"37.316"}
        ]};
    }
    if (query === "긴지역") {
        if (kind === "address.json") return {documents:[]};
        return {documents:[{place_name:"환경과학기술연구단지".repeat(12),category_group_code:"",
            address_name:"대전광역시 유성구 온천동 " + "산업과학연구로".repeat(13),x:"127.356589",y:"36.361653"}]};
    }
    if (/없는지역|결과없음|xyz/.test(query)) return {documents:[]};
    const northern = /서울|강남|홍대|마포/.test(query);
    if (query === "서울 송파구") {
        return {documents:kind === "address.json" ? [
            {address_name:"서울특별시 송파구",address_type:"REGION",x:"127.105",y:"37.515"}
        ] : []};
    }
    if (mode === "decimal" && /과천/.test(query)) {
        return {documents:kind === "address.json" ? [
            {address_name:"경기도 과천시",address_type:"REGION",x:"126.987",y:"37.429"}
        ] : []};
    }
    const district = northern?"서울특별시 강남구":"대전광역시 유성구";
    const coords = northern ? {x:"127.027",y:"37.498"} : {x:"127.356589",y:"36.361653"};
    const station = /역$/.test(query);
    if (kind==="address.json") return {documents:station?[]:[
        {address_name:district,address_type:"REGION",...coords},
        {address_name:district+" 대학로 211",address_type:"ROAD_ADDR",...coords}
    ]};
    const place = {place_name:station?query:northern?"강남역":"온천탕",category_group_code:station||northern?"SW8":"",address_name:district,...coords};
    return {documents:[place,place,{place_name:"근린공원",address_name:district,...coords}]};
}
const server = http.createServer((req,res)=>{
    const url = new URL(req.url,provider);
    const name = url.pathname.split("/").at(-1);
    const params = Object.fromEntries(url.searchParams);
    const send = (payload,status=200) => {
        res.writeHead(status,{"Content-Type":"application/json;charset=UTF-8","Cache-Control":"no-store"});
        res.end(JSON.stringify(payload));
    };
    if (name === "inspection") return send({attempts,completed,mailbox});
    if (name === "scenario" && req.method === "POST") {
        failures = new Set((params.fail||"").split(","));
        delay = Math.min(Number(params.delay)||0,6500);
        slow = params.slow || "";
        mode = params.mode || "";
        if (params.reset) {attempts={}; completed={}; mailbox=[];}
        return send({ok:true});
    }
    attempts[name]=(attempts[name]||0)+1;
    setTimeout(()=>{
        completed[name] = (completed[name] || 0) + 1;
        if (failures.has(name)) return send({error:"fixture outage"},503);
        const nx = Number(params.nx);
        switch(name){
        case "getVilageFcst": return send(hourly(nx,params));
        case "getUltraSrtNcst": {
            const values={T1H:mode==="decimal"?"-10.5":nx>=65?"-11":"20",REH:"61",WSD:"1.5",RN1:"0",PTY:"0"};
            return send(api(Object.entries(values).map(([category,obsrValue])=>({baseDate:params.base_date,baseTime:params.base_time,nx:Number(params.nx),ny:Number(params.ny),category,obsrValue}))));
        }
        case "getWthrWrnMsg":
            if (mode === "decimal") {
                const zone = "경기도(과천, 안산, 시흥, 김포, 동두천, 고양, 양주, 의정부, 구리, 남양주, 군포, 의왕, 하남, 이천, 안성, 광주, 파주남부, 용인동북부, 용인서북부, 용인남부, 여주동남부, 여주서부, 양평동부, 양평서부)";
                const t5 = day(-1)+"2100";
                const t6 = "o 한파주의보 : "+zone+", 서울";
                return send(api([{tmFc:day(-1)+"1100",t2:"(7) 한파주의보 발표 : "+zone,t3:"(7) "+t5,t5,t6},
                    {tmFc:t5,t2:"(1) 대설주의보 발표 : 제주도",t3:"(1) "+t5,t5,t6:t6+"\no 대설주의보 : 제주도"}]));
            }
            return send(api([{tmFc:day(-1)+"1600",t1:"한파주의보 발표",t2:"(1) 한파주의보 : 대전광역시",
            t3:day(-1)+"1800",t5:day(-1)+"1800",t6:"o 한파주의보 : 대전광역시"}]));
        case "getCtprvnRltmMesureDnsty": return send({response:{header:{resultCode:"00"},body:{items:[
            ...(params.sidoName === "대전" ? [{stationName:"읍내동", dataTime:day(-1).replace(/^(....)(..)(..)$/, "$1-$2-$3") + " 01:00",
                pm10Value:"10",pm10Grade1h:"1",pm25Value:"8",pm25Grade1h:"1"}] : []),
            {stationName:params.sidoName==="서울"?"강남구":"노은동",dataTime:kst().slice(0,13).replace("T"," ")+":00",pm10Value:"24",pm10Grade1h:"1",pm25Value:"11",pm25Grade1h:"1"}
        ]}}});
        case "getUVIdxV5": return send(api([{date:now().slice(0,10),h0:"1",h24:"2",h48:"3"}]));
        case "address.json": case "keyword.json": return send(location(params.query||"",name));
        case "coord2regioncode.json": return send({documents:[{region_type:"H",address_name:"서울특별시 강남구 역삼동"}]});
        case "directions": return send({routes:[{summary:{distance:160000,duration:7200}}]});
        default: return send(api([]));
        }
    }, !slow || slow===name ? delay : 0);
});
// Accept only .test mail locally and keep it in this process's memory.
const smtp = net.createServer(socket=>{
    let input="", data=null;
    socket.on("error",()=>{});
    const reply = text => socket.write(text+"\r\n");
    reply("220 localhost test fixture");
    socket.on("data",chunk=>{
        input+=chunk.toString();
        while(input.includes("\r\n")){
            const end=input.indexOf("\r\n");
            const line=input.slice(0,end);
            input=input.slice(end+2);
            if(data!==null){
                if(line==="."){
                    mailbox.push(data); data=null;
                    if(mode==="lost-reply") socket.end();
                    else reply("250 OK");
                }
                else data+=line+"\n";
            } else if (/^EHLO/i.test(line)) reply("250-localhost\r\n250 8BITMIME");
            else if (/^RCPT TO:/i.test(line)&&!/@[a-z0-9.-]+\.test>/i.test(line)) reply("550 use .test");
            else if (/^DATA/i.test(line)){data="";reply("354 Continue");}
            else if (/^QUIT/i.test(line)){reply("221 Bye");socket.end();}
            else reply("250 OK");
        }
    });
});
smtp.listen(port+2,host);
server.listen(port+1,host);
const env = {};
for (const field of ["SystemRoot","WINDIR","TEMP","TMP","USERPROFILE","JAVA_HOME","HOME","PATH","LANG"]) if(process.env[field]) env[field]=process.env[field];
Object.assign(env,{
    SERVER_ADDRESS:host, PORT:String(port), APP_BASE_URL:"http://"+host+":"+port, CODERS_IDENTITY_REQUIRED:"true", EMAIL_VERIFICATION_REQUIRED:"true",
    RATE_LIMIT_READ_PER_MINUTE:"5000",RATE_LIMIT_WRITE_PER_MINUTE:"400", DB_URL:"jdbc:h2:mem:weatherqa;MODE=MySQL;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
    DB_USERNAME:"sa",DB_PASSWORD:"",DB_DRIVER:"org.h2.Driver",SPRING_JPA_SHOW_SQL:"false",
    SMTP_HOST:host,SMTP_PORT:String(port+2),SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH:"false",SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE:"false",
    SPRING_MAIL_PROPERTIES_MAIL_SMTP_FROM:"qa@example.test",SPRING_MAIL_PROPERTIES_MAIL_SMTP_LOCALHOST:"localhost",
    WEATHER_API_KEY:"fixture",WEATHER_API_BASE_URL:provider,WEATHER_WARNING_API_KEY:"fixture",WEATHER_WARNING_API_BASE_URL:provider,
    AIR_QUALITY_API_KEY:"fixture",AIR_QUALITY_API_BASE_URL:provider,KAKAO_REST_API_KEY:"fixture",LOCATION_KAKAO_BASE_URL:provider,
    KAKAO_MOBILITY_REST_API_KEY:"fixture",KAKAO_MOBILITY_BASE_URL:provider,LIVING_WEATHER_API_KEY:"fixture",LIVING_WEATHER_API_BASE_URL:provider,
    POLLEN_API_KEY:"",POLLEN_API_BASE_URL:provider,MANAGEMENT_HEALTH_REDIS_ENABLED:"false",MANAGEMENT_HEALTH_MAIL_ENABLED:"false",
    SPRING_CONFIG_IMPORT:"optional:classpath:qa-fixture.yml"
});
const java=process.env.JAVA_HOME?path.join(process.env.JAVA_HOME,"bin",process.platform==="win32"?"java.exe":"java"):"java";
const resources=pathToFileURL(path.join(root,"src/main/resources")).href;
const args = ["-Xmx256m",...(process.argv.includes("--default-tiering") ? [] : ["-XX:TieredStopAtLevel=1"]),"-XX:ActiveProcessorCount=2","-Dfile.encoding=UTF-8","-Duser.timezone="+(process.argv.includes("--utc") ? "UTC" : "Asia/Seoul"),
    "-jar",path.resolve(root,"build/libs",first)];
if(!process.env.WEATHER_QA_PACKAGED) args.push("--spring.thymeleaf.prefix="+resources+"/templates/","--spring.web.resources.static-locations="+resources+"/static/");
async function start() {
    const release = process.env.WEATHER_QA_PG_BIN
        ? await require('./postgres.cjs').startDatabase(port+3,env,path.resolve(root,"build/libs",first)) : ()=>{};
    const runner=spawn(java,args,{cwd:root,env,windowsHide:true,stdio:"inherit"});
    let measured = false;
    runner.on("close",code=>{server.close();smtp.close();release();process.exitCode=measured ? 0 : code||0;});
    if (process.argv.includes("--startup-probe")) {
        const started = Date.now();
        const probe = async () => {
            if (runner.exitCode !== null || runner.signalCode) return;
            try {
                const response = await fetch("http://"+host+":"+port+"/actuator/health/readiness",{
                    signal:AbortSignal.timeout(3000),redirect:"error"
                });
                if(response.ok && (await response.json()).status === "UP") {
                    console.log("Local readiness ms",Date.now()-started);
                    measured = true;
                    runner.kill();
                    return;
                }
            } catch { /* The JVM may not yet be listening. */ }
            if (Date.now()-started < 150000) setTimeout(probe,200);
            else runner.kill();
        };
        setTimeout(probe,1000);
    }
    for (const sig of ["SIGTERM","SIGINT"]) process.on(sig,()=>runner.kill());
}
start().catch(error=>{
    server.close();smtp.close();
    console.error('Failed to start isolated fixture',error.code||error.message);
    process.exitCode=1;
});
