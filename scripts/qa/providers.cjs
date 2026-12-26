'use strict';

// Run on a fresh, isolated fixture. Counters belong to the mock HTTP endpoints.
const {site,provider,assert} = require('./browser-helpers.cjs');
const scenario = async query=>assert.ok((await fetch(provider+'/scenario?'+query,{method:'POST',redirect:'error'})).ok);
const count = async () => (await (await fetch(provider+'/inspection',{redirect:'error'})).json()).attempts;
const measure = async fn=>{
    const start=performance.now();
    const value=await fn();
    return [value,Math.round(performance.now()-start)];
};
const get = async (path,params={},status=200)=>{
    const response=await fetch(site+'/api/'+path+'?'+new URLSearchParams(params),{redirect:'error',signal:AbortSignal.timeout(18000)});
    assert.equal(response.status,status,path+' returned '+response.status);
    return response.json();
};
const region = {nx:60,ny:127,locationName:'서울특별시 중구'};
const daily = (place=region)=>get('weather/daily',place);
const kst = () => new Date(Date.now()+9*3600000).toISOString().slice(11,16);
async function run() {
    await scenario('delay=500&reset=1');
    const batch = () => Promise.all(['current','daily','hourly','warnings','mail-preview','planner','hourly','current']
        .map(key =>get('weather/'+key,region)));
    const [cold,coldMs] = await measure(batch);
    const counts = await count();
    assert.equal(counts.getVilageFcst,1);
    assert.equal(counts.getWthrWrnMsg,1);
    assert.equal(counts.getCtprvnRltmMesureDnsty,1);
    assert.equal(counts.getUltraSrtNcst,1);
    assert.equal(counts.getUVIdxV5,1);
    assert.equal(cold[3].status,'NONE');
    assert.equal(cold[1].morning.warningReport.status,cold[3].status);
    const [,warmMs] = await measure(batch);
    assert.deepEqual(await count(),counts);
    console.log('Eight concurrent API calls with 500 ms per provider. Cold',coldMs,'ms, repeat',warmMs,'ms.',counts);
    const [places,searchMs] = await measure(()=>get('locations/search',{query:'서울 강남구'}));
    assert.equal(places[0].kind,'REGION');
    assert.equal(places[0].partial,false);
    console.log('Two concurrent place sources, search',searchMs,'ms');
    await scenario('fail=keyword.json&reset=1');
    const partial = await get('locations/search',{query:'대전 시청'});
    assert.ok(partial.every(item=>item.partial) && partial.length);
    await scenario('');
    const full = await get('locations/search',{query:'대전 시청'});
    assert.ok(full.every(item=>!item.partial) && full.length>partial.length);
    assert.equal((await count())['keyword.json'],2);
    console.log('Partial location failure was not cached.');
    await scenario('fail=getVilageFcst&reset=1');
    const grid={nx:71,ny:111,locationName:'충청북도 청주시'};
    await get('weather/hourly',grid,503);
    assert.equal((await count()).getVilageFcst,2);
    assert.ok((await get('weather/current',region)).temperature!=null);
    await scenario('');
    await get('weather/hourly',grid);
    assert.equal((await count()).getVilageFcst,3);
    console.log('503 made exactly two attempts, next request recovered.');
    await scenario('delay=4620&slow=getUVIdxV5&reset=1');
    const [degraded,degradedMs]=await measure(()=>daily({nx:52,ny:120,locationName:'인천광역시 중구'}));
    assert.equal(degraded.morning.uvIndex,-1);
    assert.equal(degraded.morning.warningReport.status,'NONE');
    assert.equal(degraded.morning.tmp,'20');
    assert.ok(degradedMs<4600,'Delayed UV blocked the daily forecast for '+degradedMs+'ms');
    console.log('4620 ms UV delay, partial daily response after',degradedMs,'ms');
    await scenario('mode=mixed-wind&reset=1');
    const mixed={nx:62,ny:123,locationName:'서울 강남구',dayOffset:1};
    const welcome = await get('weather/mail-preview',mixed);
    const packing=welcome.details.find(item=>item.label.includes('옷차림'));
    assert.ok(packing.text.includes('방수 겉옷') && !packing.text.includes('우산'));
    assert.ok(welcome.precipitationSummary.includes('15:00') && welcome.precipitationSummary.includes('90%'));
    console.log('Calm first rain and windy evening, consistent waterproof advice in mail.');
    if(kst()>='05:10' && kst()<'23:10') {
        const late={nx:61,ny:124,locationName:'서울특별시 광진구'};
        await scenario('mode=extremes&reset=1');
        const result=await daily(late);
        assert.equal(result.morning.tmn,'14');
        assert.equal(result.morning.rangeSource.fields,'최저');
        assert.ok(result.morning.rangeSource.issuedAt.includes('T02:00'));
        await daily(late);
        assert.equal((await count()).getVilageFcst,2);
        console.log('Retrieved only missing extreme and reused both issue caches.');
    }
}
run().finally(()=>scenario('')).then(()=>console.log('PASS provider isolation and cache'))
    .catch(e=>{console.error(e.stack);process.exitCode=1;});
