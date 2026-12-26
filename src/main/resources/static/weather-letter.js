/* Deterministic presentation only: no model requests or invented measurements. */
(function (root) {
    "use strict";
    function number(value) {
        if (value === null || value === undefined || String(value).trim() === "") return null;
        var parsed = Number(value);
        return Number.isFinite(parsed) ? parsed : null;
    }
    function probability(value) {
        var n = number(value);
        return n !== null && n >= 0 && n <= 100 ? n : null;
    }
    function clean(value) {
        return String(value || "").replace(/[\u{1F300}-\u{1FAFF}\u{2600}-\u{27BF}\uFE0F\u200D]/gu, "").trim();
    }
    function defaultPeriod(dayOffset, now) {
        if (Number(dayOffset) > 0) return "MORNING";
        var hour = Number(new Intl.DateTimeFormat("en-GB", {
            timeZone: "Asia/Seoul", hour: "2-digit", hourCycle: "h23"
        }).format(now || new Date()));
        return hour < 11 ? "MORNING" : hour < 17 ? "AFTERNOON" : "EVENING";
    }
    function periods(daily) {
        return [["아침", daily.morning], ["낮", daily.afternoon], ["저녁", daily.evening]]
            .filter(function (entry) { return Boolean(entry[1]); });
    }
    function condition(point) {
        if (point?.condition) return point.condition;
        var sky = clean(point?.skyDescription || point?.sky);
        var type = clean(point?.precipitation || point?.ptyDescription);
        var hasSky = sky && !["-", "자료 없음", "정보 없음"].includes(sky);
        if (!type || ["-", "자료 없음", "정보 없음"].includes(type)) {
            return hasSky ? sky + " · 강수형태 미확인" : "자료 없음";
        }
        if (type === "없음") return hasSky ? sky : "강수 없음 · 하늘 미확인";
        return hasSky ? sky + " · " + type : type + " · 하늘 미확인";
    }
    function precipitationRisk(hour) {
        return /비|눈|소나기/.test(hour.precipitation || "") || probability(hour.precipitationProbability) >= 60;
    }
    function wetHour(hours) {
        return hours.find(precipitationRisk);
    }
    // A run of observed rows alone cannot establish a dry forecast: the start,
    // gaps within the interval and the last expected hour all matter.
    function rainCoverage(hours, startHour = 0) {
        const pops = hours.map(hour => probability(hour.precipitationProbability)).filter(p => p !== null);
        const complete = hours.length > 0 && hours.length === 24 - startHour && pops.length === hours.length &&
            hours.every((hour, index) => hour.time === String(startHour + index).padStart(2, "0") + ":00"
                && (hour.precipitation === "없음" || /비|눈|소나기/.test(hour.precipitation || "")));
        const max = pops.length ? Math.max(...pops) : null;
        const summary = max === null ? "시간별 강수확률 자료 없음"
            : (complete ? "" : "확인한 시각만 · ") + "강수확률 최대 " + max + "%";
        return {complete, max, summary};
    }
    function warningIdentity(report) {
        if (!report) return "";
        return JSON.stringify([report.status, report.region, report.referenceAt,
            (report.alerts || []).map(row=>[row.title,row.area,row.confirmed,row.appliesFrom,row.endsAt])]);
    }

    // A separately refreshed warning or a new issue must not be paired with older scores.
    function sourceConflict(daily, hourlySource, report) {
        const issued = daily?.morning?.forecastIssuedAt;
        if (issued && hourlySource?.forecastIssuedAt && Date.parse(issued) !== Date.parse(hourlySource.forecastIssuedAt)) {
            return "시간별 예보와 일별 예보의 발표 시각이 달라요. 새로고침해 주세요.";
        }
        const applied = daily?.morning?.warningReport;
        if (report && applied && warningIdentity(applied) !== warningIdentity(report)) {
            return "기상특보가 바뀌었어요. 새로고침해 주세요.";
        }
        return "";
    }

    // No client-side weather score. Three consecutive hours must all pass the server's safety rules.
    function bestWindow(hours, outlook) {
        if (!Array.isArray(outlook)) return null;
        const points = new Map(outlook.map(point => [point.time, point]));
        let best = null;
        for (let start = 0; start + 2 < hours.length; start++) {
            const slice = hours.slice(start, start + 3);
            if (slice.some(hour => number(hour.temperature) === null ||
                probability(hour.precipitationProbability) === null)) continue;
            const rows = slice.map(hour => points.get(hour.time));
            const first = Number(slice[0].time.slice(0, 2));
            if (rows.some((point, i) => !point || point.holdReason !== "" || number(point.score) < 70
                    || point.time !== String(first + i).padStart(2, "0") + ":00")) continue;
            const score = Math.min(...rows.map(row => row.score));
            if (!best || score > best.score) best = {start: slice[0].time,
                end: String(first + 3).padStart(2, "0") + ":00", score, rows, hours: slice};
        }
        return best;
    }
    function build(daily, hours, options) {
        daily = daily || {};
        hours = Array.isArray(hours) ? hours : [];
        options = options || {};
        var format = options.formatTemperature || function (value) { return number(value) === null ? "자료 없음" : value + "°C"; };
        var slots = periods(daily);
        const coverage = rainCoverage(hours, options.startHour);
        var wet = wetHour(hours);
        var lows = slots.map(function (slot) { return number(slot[1].tmn); }).filter(function (n) { return n !== null; });
        var highs = slots.map(function (slot) { return number(slot[1].tmx); }).filter(function (n) { return n !== null; });
        var temperatures = hours.map(hour => number(hour.temperature)).filter(n => n !== null);
        const representatives = slots.filter(slot => number(slot[1].tmp) !== null)
            .map(slot => slot[0] + " " + format(number(slot[1].tmp)));
        var range = lows.length || highs.length
            ? "하루 최저 " + (lows.length ? format(Math.min(...lows)) : "미제공")
                + " · 최고 " + (highs.length ? format(Math.max(...highs)) : "미제공")
            : temperatures.length
                ? "확인한 시각 " + format(Math.min(...temperatures)) + " ~ " + format(Math.max(...temperatures))
                : representatives.length ? "대표 예보 · " + representatives.join(" · ") : "기온 자료 없음";
        // A daily activity recommendation may refer to an elapsed period.
        // Keep the primary headline factual when upcoming hourly evidence is unavailable.
        var headline = slots.length ? (clean(daily.dayLabel) || "선택일") + " 기온과 강수 예보" : "시간별 날씨를 확인해 보세요";
        var dayLabel = clean(daily.dayLabel);
        var isUpcomingDay = dayLabel && dayLabel !== "오늘";
        if (wet && wet.time) {
            var phenomenon = /비|눈|소나기/.test(wet.precipitation || "") ? wet.precipitation : "강수 가능성";
            var particle = phenomenon.endsWith("눈") ? "이" : "가";
            headline = (isUpcomingDay ? dayLabel + " " : "") + wet.time + " 무렵 " + phenomenon
                + (phenomenon === "강수 가능성" ? "이 높아요." : particle + " 올 수 있어요. 외출 전 한 번 더 확인해요");
        } else if (coverage.complete && coverage.max < 30) {
            headline = isUpcomingDay ? dayLabel + " 예보에는 비 소식이 적어요. 시간별로 확인해 보세요" : "남은 시간은 비 소식이 적어요. 시간별 예보를 확인해 보세요";
        }
        var air = slots.map(function (slot) { return clean(slot[1].airQualitySummary); })
            .find(function (value) { return value && value !== "-"; }) || "측정 자료 없음";
        return {headline: headline, range: range, rain: coverage.summary, air: air, incompleteRain: !coverage.complete};
    }
    var api = {condition, wetHour, precipitationRisk, rainCoverage, bestWindow, sourceConflict, warningIdentity, build: build, number: number, probability: probability, periods: periods, defaultPeriod: defaultPeriod};
    if (typeof module !== "undefined" && module.exports) module.exports = api;
    else root.WeatherLetter = api;
})(typeof globalThis !== "undefined" ? globalThis : this);
