'use strict';

// Offline maintenance only. See README for provenance and how to save the two public files.
// Output names and administrative boundaries, never raw addresses or measured values.
const fs = require('node:fs');
const assert = require('node:assert/strict');
const {createHash} = require('node:crypto');
const [national, current] = process.argv.slice(2);
assert(national && current, 'node scripts/build-air-stations.cjs national.csv airkorea-station-info.html > air-stations.tsv');
const bytes = fs.readFileSync(national);
const csv = new TextDecoder('euc-kr', {fatal:true}).decode(bytes);
const [head, ...lines] = csv.trim().split(/\r?\n/);
assert.equal(head, '측정소구분,시도,도시,군구,측정소명,측정소코드,경도,위도,주소');
const listed = fs.readFileSync(current, 'utf8');
const active = new Map();
// Incheon changed district boundaries on 2026-07-01. Only reconcile those changes
// when the current station name and the full street + building number also agree.
const revised = new Map([
    ['중구', ['영종구', '제물포구']], ['동구', ['제물포구']], ['서구', ['검단구', '서해구']]
]);
const street = address => address.replace(/\s+/g, '').match(/[가-힣0-9]+(?:로|길)\d+(?:-\d+)?/)?.[0];
const sameStreet = (previous, listed) => street(previous) && street(previous) === street(listed);
const provinces = new Map(Object.entries({
    충청북:'충북', 충청남:'충남', 경상북:'경북', 경상남:'경남', 전라북:'전북', 전라남:'전남'
}));
const words = value => value.trim().split(/\s+/);
const key = (province, name) => province + '\t' + name;
const baseName = name => name.replace(/\([가-힣]+\)$/, '');
function provinceName(word, district) {
    const name = word.replace(/(특별자치도|특별자치시|광역시|특별시|시|도)$/, '');
    if (name === '전남광주통합') return district.endsWith('구') ? '광주' : '전남';
    return provinces.get(name) || name;
}
for (const [, label, address] of listed.matchAll(/<span class="cen">([^<>]+)<\/span><\/div>\s*<div>([^<]+)<button/g)) {
    const [region, district, subdistrict] = words(address);
    const province = provinceName(region, district);
    const id = key(province, baseName(label.trim()));
    if (!active.has(id)) active.set(id, []);
    active.get(id).push({label:label.trim(), district:province === '세종' ? '세종' : district,
        subdistrict, streetAddress:words(address).slice(2).join(' ')});
}
const rows = new Map();
for (const line of lines) {
    // Only the final (address) field can contain commas in this specific source edition.
    const fields = line.match(/^([^,"]+),([^,"]+),([^,"]+),([^,"]+),([^,"]+),(\d+),([^,"]+),([^,"]+),(.+)$/);
    assert(fields, 'Unexpected station data format. Inspect the updated source before continuing.');
    const [, type, province, , area, station, , , , raw] = fields;
    if (type !== '도시대기' || station.includes('폐쇄')) continue;
    const address = words(raw.replace(/^"|"$/g, ''));
    const renamedSejong = province === '세종' && station === '신흥동' && address[1] === '조치원읍';
    const name = renamedSejong ? address[1] : baseName(station);
    const [item, duplicate] = active.get(key(province, name)) || [];
    if (!item || duplicate) continue;
    const {label, district, subdistrict, streetAddress} = item;
    const revisedIncheon = province === '인천' && revised.get(area)?.includes(district);
    if (!revisedIncheon && district !== area && district.replace(/[시군구]$/, '') !== area) continue;
    const i = address.indexOf(revisedIncheon ? area : district);
    if (province !== '세종' && (i < 0 || i > 1)) continue;
    if (renamedSejong && !sameStreet(address.slice(2).join(' '), streetAddress)) continue;
    if (revisedIncheon && !sameStreet(address.slice(i+1).join(' '), streetAddress)) continue;
    const sub = district.endsWith('시') && subdistrict?.endsWith('구') && subdistrict === address[i+1]
        ? ' ' + subdistrict : '';
    const boundary = district + sub;
    const full = key(province, label);
    assert(!rows.has(full) || rows.get(full) === boundary, 'Ambiguous district for a station');
    assert(/^[가-힣]+\t[가-힣0-9 ().-]+$/.test(full) && /^[가-힣 ]+$/.test(boundary), 'Review station spelling');
    rows.set(full, boundary);
}
assert.equal(new Set(Array.from(rows.keys(), id => id.split('\t')[0])).size, 17, 'Missing region, inspect the two inputs');
console.error({source:createHash('sha256').update(bytes).digest('hex'), rows:lines.length, active:active.size, matched:rows.size});
process.stdout.write(Array.from(rows, ([id, area]) => id + '\t' + area).sort().join('\n') + '\n');
