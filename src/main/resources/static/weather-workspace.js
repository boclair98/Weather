/* Pure location/date helpers. No storage, network, DOM or credentials. */
(function (root) {
    "use strict";

    var koreaFormatter = new Intl.DateTimeFormat("en-CA", {
        timeZone: "Asia/Seoul", year: "numeric", month: "2-digit", day: "2-digit"
    });
    var snapshotMaxAge = 3 * 60 * 60 * 1000;

    function record(value) {
        return value !== null && typeof value === "object" && !Array.isArray(value);
    }

    function number(value) {
        if (typeof value !== "number" && typeof value !== "string") return null;
        if (typeof value === "string" && value.trim() === "") return null;
        var parsed = Number(value);
        return Number.isFinite(parsed) ? parsed : null;
    }

    function text(value) {
        if (typeof value !== "string") return "";
        return value.normalize("NFC").replace(/[\u0000-\u001f\u007f]/g, " ")
            .replace(/\s+/g, " ").trim().slice(0, 100).replace(/[\uD800-\uDBFF]$/, "");
    }

    function coordinate(value, min, max) {
        var parsed = number(value);
        return parsed !== null && parsed >= min && parsed <= max ? parsed : null;
    }

    function normalizeLocation(raw) {
        if (!record(raw)) return null;
        var nx = number(raw.nx), ny = number(raw.ny);
        var name = text(raw.locationName);
        if (!name || !Number.isInteger(nx) || nx < 1 || nx > 149
            || !Number.isInteger(ny) || ny < 1 || ny > 253) return null;
        return {
            locationName: name === "현재 위치" && text(raw.regionName) ? text(raw.regionName) : name,
            regionName: text(raw.regionName) || name,
            nx: nx,
            ny: ny,
            latitude: coordinate(raw.latitude, -90, 90),
            longitude: coordinate(raw.longitude, -180, 180)
        };
    }

    function locationContext(location) {
        const name = text(location?.locationName);
        const address = text(location?.regionName);
        if (!address || name === address) return name;
        if (!name) return address;
        // The subscription DTO accepts 200 UTF-16 units. Keep the full administrative
        // part for warning/air matching; only shorten a very long POI, never the district.
        const budget = 200 - 3 - address.length;
        const label = name.length > budget
            ? name.slice(0, budget - 1).replace(/[\uD800-\uDBFF]$/, "") + "…" : name;
        return label + " · " + address;
    }

    function locationKey(location) {
        var normalized = normalizeLocation(location);
        return normalized ? JSON.stringify([normalized.nx, normalized.ny, normalized.locationName, normalized.regionName]) : "";
    }

    function uniqueLocations(locations, limit) {
        if (!Array.isArray(locations)) return [];
        var maximum = limit === undefined ? 8 : number(limit);
        if (!Number.isInteger(maximum) || maximum < 1) return [];
        maximum = Math.min(maximum, 32);
        var seen = new Set(), result = [];
        for (var i = 0; i < locations.length && result.length < maximum; i += 1) {
            var location = normalizeLocation(locations[i]);
            if (!location) continue;
            var key = locationKey(location);
            if (seen.has(key)) continue;
            seen.add(key);
            result.push(location);
        }
        return result;
    }

    function timestamp(value) {
        if (!(value instanceof Date) && typeof value !== "string" && typeof value !== "number") return NaN;
        return new Date(value).getTime();
    }

    function normalizeDate(value) {
        if (typeof value !== "string") return null;
        var match = /^(\d{4})-?(\d{2})-?(\d{2})$/.exec(value);
        if (!match) return null;
        // Do not accept mixed delimiters, rollover dates or two-digit Date.UTC years.
        if (value.length !== 8 && value.length !== 10) return null;
        var year = Number(match[1]), month = Number(match[2]), day = Number(match[3]);
        if (year < 1000 || month < 1 || month > 12 || day < 1 || day > 31) return null;
        var date = new Date(Date.UTC(year, month - 1, day));
        if (date.getUTCFullYear() !== year || date.getUTCMonth() !== month - 1 || date.getUTCDate() !== day) return null;
        return match[1] + "-" + match[2] + "-" + match[3];
    }

    function koreaDate(offset, now) {
        var days = offset === undefined ? 0 : number(offset);
        var time = timestamp(now === undefined ? new Date() : now);
        if (!Number.isInteger(days) || Math.abs(days) > 366 || !Number.isFinite(time)) return null;
        var parts = {};
        koreaFormatter.formatToParts(new Date(time)).forEach(function (part) { parts[part.type] = part.value; });
        var date = new Date(Date.UTC(Number(parts.year), Number(parts.month) - 1, Number(parts.day) + days));
        return normalizeDate(date.toISOString().slice(0, 10));
    }

    function comparisonHour(payload, date, time) {
        var targetDate = normalizeDate(date);
        if (!record(payload) || !targetDate || normalizeDate(payload.forecastDate) !== targetDate
            || typeof time !== "string" || !/^(?:[01]\d|2[0-3]):[0-5]\d$/.test(time)
            || !Array.isArray(payload.hours)) return null;
        var matches = payload.hours.filter(function (hour) { return record(hour) && hour.time === time; });
        // Ambiguous duplicate times are unavailable, never silently selected.
        return matches.length === 1 ? Object.assign({}, matches[0]) : null;
    }

    function validSnapshot(snapshot, location, dayOffset, now) {
        var offset = dayOffset === undefined ? 0 : number(dayOffset);
        var current = timestamp(now === undefined ? new Date() : now);
        if (!record(snapshot) || !record(snapshot.forecast) || !Number.isFinite(current)
            || !Number.isInteger(offset) || offset < 0 || offset > 2) return false;
        var key = locationKey(location);
        if (!key || locationKey(snapshot.location) !== key) return false;
        var date = normalizeDate(snapshot.forecast.forecastDate);
        if (!date || date !== koreaDate(offset, current)) return false;
        if (typeof snapshot.savedAt !== "string" || !/T.*(?:Z|[+-]\d{2}:\d{2})$/.test(snapshot.savedAt)) return false;
        var saved = timestamp(snapshot.savedAt);
        return Number.isFinite(saved) && saved <= current && current - saved <= snapshotMaxAge;
    }

    // Share only the grid and the administrative part of a location. A reverse
    // geocoder or old preference can contain a precise street address.
    function shareRegion(raw) {
        const location = normalizeLocation(raw);
        if (!location) return "공유 지역";
        const area = location.regionName.split(/\s+·\s+/).pop().trim();
        const region = [];
        for (const part of area.split(/\s+/)) {
            const province = /^(서울|부산|대구|인천|광주|대전|울산|세종|경기|강원|충북|충남|전북|전남|경북|경남|제주)$/;
            if (!/^[가-힣0-9·]{2,20}[시도군구읍면동리]$/.test(part)
                && !/^[가-힣][시도군구읍면동리]$/.test(part) && !province.test(part)) break;
            if (!/^[가-힣]/.test(part)) break;
            region.push(part);
            if (/[읍면동리]$/.test(part) || region.length >= 4) break;
        }
        return region.join(" ") || "공유 지역";
    }

    // Do not expose a full street address just to disambiguate saved places.
    function displayName(place, places) {
        const peers = uniqueLocations(places.filter(p => p?.locationName === place.locationName), places.length);
        if (peers.length < 2) return place.locationName;
        const key = locationKey(place);
        const prefix = (item, length) => shareRegion(item).split(/\s+/).slice(0, length).join(" ");
        for (let length = 2; length <= 4; length++) {
            const label = prefix(place, length);
            if (label !== place.locationName && label !== "공유 지역" &&
                    peers.every(item => locationKey(item) === key || prefix(item, length) !== label)) {
                return place.locationName + " · " + label;
            }
        }
        return place.locationName + " · " + (peers.findIndex(item => locationKey(item) === key) + 1) + "번";
    }

    function shareDate(params, now) {
        if (params.has("date")) {
            const date = normalizeDate(params.get("date"));
            const offset = [0,1,2].find(day => koreaDate(day, now) === date);
            return {offset: offset ?? 0, expired: offset === undefined};
        }
        const day = number(params.get("day"));
        return {offset: [1,2].includes(day) ? day : 0, expired:false};
    }

    function escapeCalendar(value) {
        return String(value || "").replace(/([,;\\])/g, "\\$1").replace(/\r\n?|\n/g, "\\n");
    }

    // RFC 5545 section 3.1 counts octets. Never split a UTF-8 code point.
    function foldCalendarLine(line) {
        const encoder = new TextEncoder();
        let output = "", size = 0;
        for (const character of line) {
            const length = encoder.encode(character).length;
            if (size + length > 75) {
                output += "\r\n ";
                size = 1;
            }
            output += character;
            size += length;
        }
        return output;
    }

    function calendar({date, start, end, name, title, description}, now = new Date()) {
        const validDate = normalizeDate(date);
        const clock = /^(?:[01]\d|2[0-3]):[0-5]\d$/;
        if (!validDate || !clock.test(start) || !clock.test(end) || start === end) return null;
        const last = new Date(validDate + "T00:00:00Z");
        if (end < start) last.setUTCDate(last.getUTCDate() + 1);
        const stamp = (day, time) => day.replaceAll("-", "") + "T" + time.replace(":", "") + "00";
        const place = escapeCalendar(name);
        return [
            "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Weather Brief//KR", "X-WR-TIMEZONE:Asia/Seoul",
            "BEGIN:VTIMEZONE", "TZID:Asia/Seoul", "BEGIN:STANDARD", "DTSTART:19700101T000000",
            "TZOFFSETFROM:+0900", "TZOFFSETTO:+0900", "TZNAME:KST", "END:STANDARD", "END:VTIMEZONE",
            "BEGIN:VEVENT", "DTSTAMP:" + now.toISOString().replace(/[-:]/g, "").replace(/\.\d{3}Z$/, "Z"),
            "UID:" + now.getTime() + "@weather.coders.kr",
            "DTSTART;TZID=Asia/Seoul:" + stamp(validDate,start),
            "DTEND;TZID=Asia/Seoul:" + stamp(last.toISOString().slice(0,10),end),
            "SUMMARY:" + place + " " + escapeCalendar(title),
            "LOCATION:" + place, "DESCRIPTION:" + escapeCalendar(description), "END:VEVENT", "END:VCALENDAR", ""
        ].map(foldCalendarLine).join("\r\n");
    }

    var api = {
        calendar, shareDate, shareRegion, displayName,
        normalizeDate: normalizeDate,
        normalizeLocation: normalizeLocation,
        locationKey: locationKey,
        locationContext: locationContext,
        uniqueLocations: uniqueLocations,
        koreaDate: koreaDate,
        comparisonHour: comparisonHour,
        validSnapshot: validSnapshot
    };
    if (typeof module !== "undefined" && module.exports) module.exports = api;
    else root.WeatherWorkspace = api;
})(typeof globalThis !== "undefined" ? globalThis : this);
