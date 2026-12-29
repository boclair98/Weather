/* DOM rendering for the selected place. Values come from matching API snapshots. */
(function (root) {
    "use strict";
    const get = id => document.getElementById(id);
    const set = (id, value) => { get(id).textContent = value; };
    const official = "https://www.weather.go.kr/w/special-report/overall.do";
    function warningTimes(alert, report, formatTime) {
        const times = document.createElement("span");
        times.className = "warning-times";
        const add = (label, at) => {
            const stamp = document.createElement("span");
            if (at && Number.isFinite(Date.parse(at))) {
                const time = document.createElement("time");
                const full = formatTime(at);
                time.dateTime = at;
                time.title = full + " (한국 시간)";
                time.setAttribute("aria-label", full);
                time.textContent = full.replace(/(\d+)월\s*(\d+)일\s*/, "$1/$2 ");
                stamp.append(label + " ", time);
            } else {
                stamp.textContent = label + " 미확인";
            }
            times.append(stamp);
        };
        if (alert.announcedAt || alert.effectiveAt) {
            add("발표", alert.announcedAt);
            add("발효", alert.effectiveAt);
        } else {
            add("발표·발효", null);
            if (report.bulletinAt) add("현황 발표", report.bulletinAt);
        }
        if (alert.endsAt) add("종료", alert.endsAt);
        return times;
    }

    function renderWarnings(report, formatTime, retry, dayOffset = 0) {
        const banner = get("warningBanner");
        banner.hidden = false;
        banner.replaceChildren();
        banner.dataset.status = report?.status || "UNAVAILABLE";
        const copy = document.createElement("div");
        const heading = document.createElement("strong");
        const list = report?.alerts || [];
        const label = {NONE: "발효 중인 기상특보 없음", SCHEDULED: "기상특보 발효 예정",
            UNKNOWN_REGION: "특보 적용 지역 미확인", CHECK_AREA: "특보 세부 구역 확인 필요",
            ACTIVE: "기상특보 발효 중", UNAVAILABLE: "기상특보 조회 실패"};
        heading.textContent = label[banner.dataset.status] || label.UNAVAILABLE;
        const single = list.length === 1 && list[0].confirmed && ["ACTIVE","SCHEDULED"].includes(banner.dataset.status);
        if (dayOffset > 0 && list.length) {
            const note = document.createElement("small");
            note.textContent = "현재 특보 현황 · " + (dayOffset === 1 ? "내일" : "모레") + " 적용 여부는 발효 시각을 확인하세요.";
            copy.append(note);
        }
        if (!single) copy.appendChild(heading);
        for (const alert of list) {
            const row = document.createElement("div");
            const title = document.createElement("b");
            const suffix = !alert.confirmed ? " · 적용 여부 확인 필요"
                : single ? (banner.dataset.status === "ACTIVE" ? " 발효 중" : " 발효 예정") : "";
            title.textContent = alert.title + suffix;
            const area = document.createElement("span");
            // Only a confirmed match may replace a province-wide list with the chosen district.
            area.textContent = (alert.confirmed && report.region) || alert.area || "구역 미확인";
            row.append(title, area, warningTimes(alert, report, formatTime));
            copy.append(row);
        }
        if (report?.referenceAt || list.length) {
            const time = formatTime(report.referenceAt);
            const noAlerts = banner.dataset.status === "NONE" && !list.length;
            const meta = document.createElement("details");
            const summary = document.createElement("summary");
            const reference = new Date(report.referenceAt);
            const sameDate = Number.isFinite(reference.getTime()) &&
                Math.floor((reference.getTime() + 9 * 3600000) / 86400000) === Math.floor((Date.now() + 9 * 3600000) / 86400000);
            summary.textContent = noAlerts ? (sameDate ? time.slice(-5) : time) + " 기준" : list.length ? "특보 구역·시각" : "기준 시각";
            meta.append(summary);
            for (const alert of list) {
                const zone = document.createElement("div");
                zone.textContent = alert.title + " 발표 구역 · " + (alert.area || "미확인");
                meta.append(zone);
            }
            meta.append([report.region, "특보 현황 " + time,
                report.bulletinAt && "통보문 발표 " + formatTime(report.bulletinAt),
                "조회 " + formatTime(report.fetchedAt)].filter(Boolean).join(" · "));
            if (!list.length && !noAlerts) {
                const note = document.createElement("small");
                note.textContent = [report.region, "현황 " + time].filter(Boolean).join(" · ");
                copy.append(note);
            }
            copy.append(meta);
        }
        const link = document.createElement("a");
        link.href = official;
        link.textContent = "기상청 특보 ↗";
        link.target = "_blank";
        link.rel = "noopener noreferrer";
        banner.append(copy, link);
        if (banner.dataset.status === "UNAVAILABLE") {
            const retryButton = document.createElement("button");
            retryButton.type = "button";
            retryButton.textContent = "특보 다시 확인";
            retryButton.className = "retry-source";
            retryButton.addEventListener("click", retry);
            banner.appendChild(retryButton);
        }
    }

    function renderNeeds({daily, hours, startHour, current, date, dayOffset, warnings, stored, hourlyFallback, selected, format, formatTime, loading, onJump}) {
        const {number, probability, wetHour, precipitationRisk, rainCoverage} = root.WeatherLetter;
        const coverage = rainCoverage(hours, startHour);
        const outlook = daily?.outlook || [];
        const wet = wetHour(hours);
        const currentWet = current && !current.fallback && /눈|비|빗방울|소나기/.test(current.precipitationType);
        const jump = get("nextPrecipitation");
        const prefix = ["오늘", "내일", "모레"][dayOffset] + " " + date.slice(5).replace("-", "/");
        set("changeLabel", prefix + " · 비·눈 예보" + (hourlyFallback ? " · 이전 자료" : ""));
        let context = "";
        if (wet) {
            const p = probability(wet.precipitationProbability);
            const type = /눈|비|소나기/.test(wet.precipitation) ? wet.precipitation + " 예보" : "강수 가능성";
            jump.textContent = wet.time + " " + type + "  →";
            context = (currentWet ? "최근 " + current.precipitationType + " 관측 · " : "") +
                (p === null ? "강수확률 미확인" : "강수확률 " + p + "%") +
                (coverage.complete ? "" : " · 일부 시각 미확인");
        } else if (loading && !hours.length) {
            jump.textContent = "시간별 예보 확인 중";
        } else if (hours.length) {
            jump.textContent = currentWet ? current.precipitationType + " 관측 중"
                : coverage.complete ? "비·눈 예보 없음" : "강수 자료 일부 미확인";
            context = hours[0].time + "–" + hours.at(-1).time + " · " + coverage.summary;
        } else {
            jump.textContent = "시간별 강수 자료 없음";
            context = currentWet ? "최근 " + current.precipitationType + " 관측" : "비·눈 시각을 확인할 수 없어요.";
        }
        jump.disabled = !wet;
        jump.onclick = wet ? () => onJump(wet) : null;
        set("changeContext", context);

        const low = number(daily?.morning?.tmn);
        const high = number(daily?.morning?.tmx);
        set("heroTemperatureRange", !daily && loading ? "하루 예보 확인 중" :
            "하루 예보 · 최저 " + (low === null ? "미제공" : format(low)) + "  ·  최고 " + (high === null ? "미제공" : format(high)));
        const source = daily?.morning?.rangeSource;
        get("rangeSource").hidden = !source;
        set("rangeSource", source ? source.fields + " · 기상청 " + formatTime(source.issuedAt) + " 발표" : "");
        const matching = hours.map(point => outlook.find(row => row.time === point.time))
            .filter(row => row && number(row.feelsLike) !== null);
        const selectedTime = selected?.time?.replace(/^(\d\d)(\d\d)$/, "$1:$2");
        const active = dayOffset && outlook.find(row => row.time === selectedTime && number(row.feelsLike) !== null);
        const next = active || matching[0] || (!hours.length && !loading ? outlook.find(row => number(row.feelsLike) !== null &&
            Date.parse(date + "T" + row.time + ":00+09:00") >= Date.now()) : null);
        const cold = !current?.fallback && current && (current.temperature <= -5 || current.apparentTemperature <= -5);
        const activeCold = warnings?.alerts?.some(alert => alert.confirmed && alert.title.includes("한파")
            && (!alert.appliesFrom || Date.parse(alert.appliesFrom) <= Date.now())
            && (!alert.endsAt || Date.parse(alert.endsAt) > Date.now()));
        const protectCold = cold || dayOffset === 0 && activeCold;
        const details = new Set();
        let outer = next?.outer;
        if (protectCold) {
            outer = "두꺼운 패딩 또는 방한 코트";
            details.add("목도리·장갑");
        }
        if (next?.essentials && next.essentials !== "시간별 예보 확인") {
            for (const item of next.essentials.split(" · ")) details.add(item);
        }
        if (wet || currentWet) {
            if ((currentWet && current.windSpeed >= 8) || details.has("방수 겉옷") ||
                hours.some(hour => precipitationRisk(hour) && hour.windSpeed >= 8)) {
                details.add("방수 겉옷");
                details.delete("우산");
            } else details.add("우산");
            if (hours.some(point => /눈/.test(point.precipitation || "")) || /눈/.test(current?.precipitationType || "")) details.add("미끄럼 방지 신발");
        }
        set("packingLabel", "외출 준비" + (stored ? " · 저장 자료" : next && !protectCold ? " · " + next.time + " 기준" : ""));
        set("heroOuter", outer || (loading ? "옷차림 확인 중" : "옷차림을 판단할 예보가 부족해요"));
        set("heroEssentials", Array.from(details).join(" · ") || next?.footwear || "");
    }
    root.WeatherOverview = {renderWarnings, renderNeeds};
})(globalThis);
