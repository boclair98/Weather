(() => {
    "use strict";
    // Keep the first search usable when the optional font CDN responds late.
    const webfont = document.getElementById("weatherWebfont");
    if (webfont.sheet) webfont.media = "all";
    else webfont.addEventListener("load", () => { webfont.media = "all"; }, {once:true});
    const signedIn = document.currentScript.dataset.signedIn === "true";
    const donationWidgetSelectors = [
        "[data-coders-donate]",
        "[data-coders-donation]",
        "[data-coders-support]",
        "#coders-donate",
        ".coders-donate",
        '[id*="coders-donate" i]',
        '[class*="coders-donate" i]',
        '[id*="coders-sponsor" i]',
        '[class*="coders-sponsor" i]'
    ];
    const removeDonationWidgets = () => {
        document.querySelectorAll(donationWidgetSelectors.join(",")).forEach((widget) => widget.remove());
    };
    removeDonationWidgets();
    new MutationObserver(removeDonationWidgets).observe(document.body, { childList: true, subtree: true });
    const subscriptionDraftKey = "weather-subscription-draft";
    const recentLocationsKey = "weather-recent-locations";
    const savedLocationsKey = "weather-saved-locations";
    const legacyLocationsKey = "weather-favorite-locations";
    const preferencesKey = "weather-preferences";
    const lastLocationKey = "weather-last-location";
    const snapshotKey = "weather-last-snapshot-v2";
    const mainContent = document.getElementById("mainContent");
    const locationSearchDialog = document.getElementById("weatherSearch");
    let locationSearchInvoker = null;
    const closeLocationSearchButton = document.getElementById("closeLocationSearch");
    const locationSearchHeading = document.getElementById("locationSearchHeading");
    const locationSearchIntro = document.getElementById("locationSearchIntro");
    const locationQuery = document.getElementById("locationQuery");
    const locationSearchControls = document.getElementById("locationSearchControls");
    const locationResults = document.getElementById("locationResults");
    const locationMeta = document.getElementById("locationMeta");
    const favoriteLocations = document.getElementById("favoriteLocations");
    const clearLocationQueryButton = document.getElementById("clearLocationQuery");
    const searchResult = document.getElementById("searchResult");
    const subscriptionResult = document.getElementById("subscriptionResult");
    const subscribeDrawer = document.querySelector(".subscribe-drawer");
    const openSubscribeNav = document.getElementById("openSubscribeNav");
    const submitButton = document.getElementById("submitButton");
    const emailInput = document.getElementById("email");
    const requestEmailVerificationButton = document.getElementById("requestEmailVerification");
    const emailVerificationCodePanel = document.getElementById("emailVerificationCodePanel");
    const emailVerificationCodeInput = document.getElementById("emailVerificationCode");
    const confirmEmailVerificationButton = document.getElementById("confirmEmailVerification");
    const emailVerificationTokenInput = document.getElementById("emailVerificationToken");
    const emailVerificationStatus = document.getElementById("emailVerificationStatus");
    const searchButton = document.getElementById("searchLocation");
    const currentLocationButton = document.getElementById("currentLocation");
    const weatherPreview = document.getElementById("weatherPreview");
    const weatherPreviewTitle = document.getElementById("weatherPreviewTitle");
    const weatherPreviewMain = document.getElementById("weatherPreviewMain");
    const dataFreshness = document.getElementById("dataFreshness");
    const favoriteLocationButton = document.getElementById("favoriteLocation");
    const refreshWeatherButton = document.getElementById("refreshWeather");
    const unitToggle = document.getElementById("unitToggle");
    const themeToggle = document.getElementById("themeToggle");
    const previewBriefingButton = document.getElementById("previewBriefing");
    const printWeatherButton = document.getElementById("printWeather");
    const snapshotNote = document.getElementById("snapshotNote");
    const briefingPreviewDialog = document.getElementById("briefingPreviewDialog");
    const closeBriefingPreviewButton = document.getElementById("closeBriefingPreview");
    const briefingPreviewTitle = document.getElementById("briefingPreviewTitle");
    const briefingPreviewDate = document.getElementById("briefingPreviewDate");
    const briefingPreviewDecision = document.getElementById("briefingPreviewDecision");
    const briefingPreviewDecisionDetail = document.getElementById("briefingPreviewDecisionDetail");
    const briefingPreviewTemp = document.getElementById("briefingPreviewTemp");
    const briefingPreviewRain = document.getElementById("briefingPreviewRain");
    const briefingPreviewAir = document.getElementById("briefingPreviewAir");
    const briefingPreviewHeadline = document.getElementById("briefingPreviewHeadline");
    const briefingPreviewStyle = document.getElementById("briefingPreviewStyle");
    const briefingPreviewAction = document.getElementById("briefingPreviewAction");
    const outingScore = document.getElementById("outingScore");
    const outingScoreLabel = document.getElementById("outingScoreLabel");
    const weatherDecisionHeadline = document.getElementById("weatherDecisionHeadline");
    const weatherDecisionDetail = document.getElementById("weatherDecisionDetail");
    const weatherDetail = document.getElementById("weatherDetail");
    const personalizationSummary = document.getElementById("personalizationSummary");
    const decisionExplanation = document.getElementById("decisionExplanation");
    const riskFactorList = document.getElementById("riskFactorList");
    const weatherAir = document.getElementById("weatherAir");
    const weatherAirStation = document.getElementById("weatherAirStation");
    const warningBanner = document.getElementById("warningBanner");
    const uvDisplay = document.getElementById("uvDisplay");
    const uvAdvice = document.getElementById("uvAdvice");
    const pollenDisplay = document.getElementById("pollenDisplay");
    const pollenAdvice = document.getElementById("pollenAdvice");
    const safetySummary = document.getElementById("safetySummary");
    const routeOrigin = document.getElementById("routeOrigin");
    const routeDestination = document.getElementById("routeDestination");
    let routePicker = null;
    const routeChoices = new Map();
    const loadRouteBriefingButton = document.getElementById("loadRouteBriefing");
    const routeResult = document.getElementById("routeResult");
    const routeHeadline = document.getElementById("routeHeadline");
    const routePlaces = document.getElementById("routePlaces");
    const routeMetrics = document.getElementById("routeMetrics");
    const routeChecklist = document.getElementById("routeChecklist");
    const styleHeadline = document.getElementById("styleHeadline");
    const styleSummary = document.getElementById("styleSummary");
    const styleTop = document.getElementById("styleTop");
    const styleBottom = document.getElementById("styleBottom");
    const styleFootwear = document.getElementById("styleFootwear");
    const styleOuter = document.getElementById("styleOuter");
    const styleColor = document.getElementById("styleColor");
    const styleCaution = document.getElementById("styleCaution");
    const actionUmbrella = document.getElementById("actionUmbrella");
    const actionMask = document.getElementById("actionMask");
    const actionOutdoor = document.getElementById("actionOutdoor");
    const dailyInsight = document.getElementById("dailyInsight");
    const dailyInsightLabel = document.getElementById("dailyInsightLabel");
    const dailyHeadline = document.getElementById("dailyHeadline");
    const dailyTrend = document.getElementById("dailyTrend");
    const dailyRain = document.getElementById("dailyRain");
    const goOutWindow = document.getElementById("goOutWindow");
    const goOutWindowTitle = document.getElementById("goOutWindowTitle");
    const goOutWindowScore = document.getElementById("goOutWindowScore");
    const goOutWindowTime = document.getElementById("goOutWindowTime");
    const goOutWindowConfidence = document.getElementById("goOutWindowConfidence");
    const goOutWindowTrack = document.getElementById("goOutWindowTrack");
    const goOutWindowReason = document.getElementById("goOutWindowReason");
    const goOutWindowPacking = document.getElementById("goOutWindowPacking");
    const useGoOutWindow = document.getElementById("useGoOutWindow");
    const subscribeGoOutWindow = document.getElementById("subscribeGoOutWindow");
    const dailyPeriods = document.getElementById("dailyPeriods");
    const dailyPeriodsHeading = document.getElementById("dailyPeriodsHeading");
    const dailyPeriodsHeadingWrap = document.getElementById("dailyPeriodsHeadingWrap");
    const hourlyWeather = document.getElementById("hourlyWeather");
    const hourlyHeadline = document.getElementById("hourlyHeadline");
    const hourlyRainSummary = document.getElementById("hourlyRainSummary");
    const hourlyTrack = document.getElementById("hourlyTrack");
    const toggleHourlyForecastButton = document.getElementById("toggleHourlyForecast");
    const hourlySource = document.getElementById("hourlySource");
    const hourlyError = document.getElementById("hourlyError");
    const openWeatherMobile = document.getElementById("openWeatherMobile");
    const openSubscribeMobile = document.getElementById("openSubscribeMobile");
    const shareWeather = document.getElementById("shareWeather");
    const weatherPlanner = document.getElementById("weatherPlanner");
    const plannerHeadline = document.getElementById("plannerHeadline");
    const plannerRecommendation = document.getElementById("plannerRecommendation");
    const plannerDays = document.getElementById("plannerDays");
    const plannerPacking = document.getElementById("plannerPacking");
    const plannerError = document.getElementById("plannerError");
    const plannerQuality = document.getElementById("plannerQuality");
    const plannerFreshness = document.getElementById("plannerFreshness");
    const plannerSource = document.getElementById("plannerSource");
    const addPlannerCalendar = document.getElementById("addPlannerCalendar");
    const advancedWeatherTools = document.querySelector(".advanced-tools");
    const decisionWindow = document.getElementById("decisionWindow");
    const decisionDate = document.getElementById("decisionDate");
    const decisionTime = document.getElementById("decisionTime");
    const decisionFlex = document.getElementById("decisionFlex");
    const decisionDuration = document.getElementById("decisionDuration");
    const loadDecisionWindowButton = document.getElementById("loadDecisionWindow");
    const decisionResult = document.getElementById("decisionResult");
    const decisionHeadline = document.getElementById("decisionHeadline");
    const decisionRationale = document.getElementById("decisionRationale");
    const decisionImprovement = document.getElementById("decisionImprovement");
    const decisionCandidates = document.getElementById("decisionCandidates");
    const decisionBasis = document.getElementById("decisionBasis");
    const decisionScoreRule = document.getElementById("decisionScoreRule");
    const decisionScoreRows = document.getElementById("decisionScoreRows");
    const decisionPacking = document.getElementById("decisionPacking");
    const decisionError = document.getElementById("decisionError");
    const addDecisionCalendar = document.getElementById("addDecisionCalendar");
    const routePlanner = document.getElementById("routePlanner");
    const installApp = document.getElementById("installApp");
    const mobileInstall = document.getElementById("installFromSettings");
    const networkStatus = document.getElementById("networkStatus");
    const heroWeatherCard = document.getElementById("heroWeatherCard");
    const heroWeatherLocation = document.getElementById("heroWeatherLocation");
    const heroWeatherTemperature = document.getElementById("heroWeatherTemperature");
    const heroWeatherStatus = document.getElementById("heroWeatherStatus");
    const heroWeatherIcon = document.getElementById("heroWeatherIcon");
    const heroWeatherCondition = document.getElementById("heroWeatherCondition");
    const heroWeatherFeelsLike = document.getElementById("heroWeatherFeelsLike");
    const heroWeatherPrecipitation = document.getElementById("heroWeatherPrecipitation");
    const heroWeatherWind = document.getElementById("heroWeatherWind");
    const heroWeatherObservedAt = document.getElementById("heroWeatherObservedAt");
    const heroWeatherAction = document.getElementById("heroWeatherAction");
    const heroWeatherActionLabel = document.getElementById("heroWeatherActionLabel");
    let selectedLocation = null;
    let previewPeriod = WeatherLetter.defaultPeriod(0);
    let forecastDayOffset = 0;
    let dailyForecast = null;
    let weatherPlannerData = null;
    let weatherDecisionData = null;
    let goOutWindowData = null;
    let currentObservation = null;
    let temperatureUnit = "C";
    let themeMode = "light";
    let weatherLoadVersion = 0;
    let latestWarnings = null;
    let usingSnapshot = false;
    let hourlyProvenance = null;
    let dailyLoading = false;
    let hoursLoading = false;
    let mailPreviewData = null;
    let mailPreviewSequence = 0;
    let routeData = null;
    let routeVersion = 0;
    let locationSearchVersion = 0;
    let autocompleteTimer;
    let compareSearch = false;
    let addedComparisonPlace = null;
    let currentKoreanDate = WeatherWorkspace.koreaDate();
    let lastForecastRequest = null;
    let afterLocation = null;
    let hourlyForecastHours = [];
    let hourlyForecastExpanded = false;
    let subscriptionSource = "direct";
    let currentSubscriptionActive = false;
    const initialHourlyForecastCount = 12;
    const requestControllers = new Map();
    const apiCache = new Map();
    let installPrompt = null;

    // Decision tools are useful, but the primary flow remains weather information.
    routePlanner.insertAdjacentElement("afterend", decisionWindow);

    const savedPreferences = readPreferences();
    temperatureUnit = savedPreferences.temperatureUnit;
    themeMode = savedPreferences.themeMode;
    document.getElementById("temperatureSensitivity").value = savedPreferences.temperatureSensitivity;
    document.getElementById("activityType").value = savedPreferences.activityType;
    applyTheme();
    updateUnitToggle();
    migrateLegacyLocations();

    function readPreferences() {
        try {
            const saved = JSON.parse(localStorage.getItem(preferencesKey) || "{}");
            return {
                temperatureSensitivity: ["NONE", "COLD", "HEAT"].includes(saved.temperatureSensitivity)
                    ? saved.temperatureSensitivity : "NONE",
                activityType: ["DAILY", "COMMUTE", "OUTDOOR", "FORMAL"].includes(saved.activityType)
                    ? saved.activityType : "DAILY",
                temperatureUnit: saved.temperatureUnit === "F" ? "F" : "C",
                themeMode: saved.themeMode === "dark" ? "dark" : "light"
            };
        } catch (error) {
            return {
                temperatureSensitivity: "NONE",
                activityType: "DAILY",
                temperatureUnit: "C",
                themeMode: "light"
            };
        }
    }

    function savePreferences() {
        writeLocalValue(preferencesKey, JSON.stringify({
            temperatureSensitivity: document.getElementById("temperatureSensitivity").value,
            activityType: document.getElementById("activityType").value,
            temperatureUnit,
            themeMode
        }));
    }

    function applyTheme() {
        document.body.dataset.theme = themeMode;
        document.querySelector('meta[name="theme-color"]').content = themeMode === "dark" ? "#0e1a27" : "#f5f8fc";
        themeToggle.textContent = themeMode === "dark" ? "☀ 밝게" : "☾ 어둡게";
        themeToggle.setAttribute("aria-pressed", String(themeMode === "dark"));
    }

    function toggleTheme() {
        themeMode = themeMode === "dark" ? "light" : "dark";
        applyTheme();
        savePreferences();
    }

    function updateUnitToggle() {
        unitToggle.textContent = temperatureUnit === "C" ? "°C" : "°F";
        unitToggle.setAttribute("aria-label", temperatureUnit === "C"
            ? "°C · 화씨로 전환" : "°F · 섭씨로 전환");
    }

    function toggleTemperatureUnit() {
        temperatureUnit = temperatureUnit === "C" ? "F" : "C";
        updateUnitToggle();
        savePreferences();
        rerenderWeatherData();
    }

    function rerenderWeatherData() {
        if (selectedLocation && dailyForecast) {
            renderDailyInsight();
            renderSelectedPeriod(selectedLocation);
        }
        if (currentObservation) renderCurrentObservation(currentObservation);
        if (hourlyForecastHours.length) {
            renderWeatherLetter();
            renderHourlyForecastItems();
        }
        if (weatherPlannerData) renderWeatherPlanner(weatherPlannerData);
        if (weatherDecisionData) renderWeatherDecision(weatherDecisionData);
        if (routeData) renderRouteBriefing(routeData);
        if (selectedLocation) updateOverview();
        if (briefingPreviewDialog.open) renderBriefingPreview();
    }

    function openBriefingPreview() {
        if (!selectedLocation) {
            afterLocation = openBriefingPreview;
            openLocationSearch();
            locationMeta.textContent = "미리 볼 지역을 선택하면 날씨 메일이 열려요.";
            return;
        }
        if (!briefingPreviewDialog.open) {
            if (document.activeElement === document.body) previewBriefingButton.focus({preventScroll: true});
            mailPreviewData = null;
            briefingPreviewDialog.querySelector(".letter-preview-details").open = false;
            briefingPreviewDialog.showModal();
        }
        briefingPreviewDialog.scrollTop = 0;
        renderBriefingPreview();
        if (!mailPreviewData) loadBriefingPreview();
    }

    async function loadBriefingPreview() {
        const location = selectedLocation;
        const version = weatherLoadVersion;
        const sequence = ++mailPreviewSequence;
        const active = () => sequence === mailPreviewSequence && version === weatherLoadVersion && briefingPreviewDialog.open;
        const params = new URLSearchParams({
            nx: location.nx, ny: location.ny, locationName: locationContext(location),
            dayOffset: forecastDayOffset, temperatureSensitivity: document.getElementById("temperatureSensitivity").value,
            activityType: document.getElementById("activityType").value
        });
        briefingPreviewDialog.setAttribute("aria-busy","true");
        document.getElementById("retryPreview").hidden = true;
        try {
            const data = await requestJson("/api/weather/mail-preview?" + params, {key: "mail-preview", forceRefresh: true});
            if (!active()) return;
            mailPreviewData = data;
            renderBriefingPreview();
        } catch (error) {
            if (!active() || error.name === "AbortError") return;
            briefingPreviewDecision.textContent = getNetworkError(error, "미리보기를 가져오지 못했어요.");
            document.getElementById("retryPreview").hidden = false;
        } finally {
            if (active()) briefingPreviewDialog.setAttribute("aria-busy","false");
        }
    }

    function sourceTerms(row) {
        const term = document.createElement("dt");
        const body = document.createElement("dd");
        term.textContent = row.label;
        for (const [index, part] of row.text.split(/(\d+(?:\.\d+)?(?:㎍\/㎥|m\/s))/g).entries()) {
            if (index % 2 === 0) {
                body.append(part);
            } else {
                const measurement = document.createElement("span");
                measurement.className = "measurement";
                measurement.textContent = part;
                body.append(measurement);
            }
        }
        return [term, body];
    }

    function renderBriefingPreview() {
        const letter = mailPreviewData;
        briefingPreviewTitle.textContent = selectedLocation.locationName + " · " + (letter?.editionLabel || "날씨 메일");
        document.getElementById("previewEdition").textContent = letter?.summaryLabel || "날씨 한편";
        const details = letter?.details || [];
        const highlights = details.filter(row => row.highlight).map(row => {
            const block = document.createElement("div");
            const label = document.createElement("strong");
            label.textContent = row.label;
            block.append(label, row.highlight);
            return block;
        });
        document.getElementById("previewSafety").replaceChildren(...highlights);
        briefingPreviewDate.textContent = (letter ? letter.dateLabel + " · " + (letter.displayTimeLabel || letter.forecastTimeLabel)
            : localDateValue(forecastDayOffset)) + " · 섭씨(°C) · 한국 시간";
        briefingPreviewDecision.textContent = letter?.headline || "메일 내용을 확인하고 있어요.";
        briefingPreviewDecisionDetail.textContent = letter ? [...new Set([letter.temperature, letter.condition])].join(" · ") : "";
        briefingPreviewTemp.textContent = letter?.temperatureSummary || "—";
        briefingPreviewRain.textContent = letter?.precipitationSummary || "—";
        briefingPreviewAir.textContent = letter?.airQualitySummary || "—";
        briefingPreviewHeadline.textContent = letter ? (letter.fallbackMessage ? letter.fallbackMessage + " " : "") +
            "발표 " + letter.issuedAtLabel + " · 조회 " + letter.fetchedAtLabel : "";
        const rows = (letter?.hourlyDataAvailable === false ? [] : letter?.hours || []).map(hour => {
            const row = document.createElement("div");
            const time = document.createElement("span"), temperature = document.createElement("strong");
            const condition = document.createElement("span");
            time.textContent = hour.time;
            temperature.textContent = hour.temperature;
            condition.textContent = hour.condition + " · " + hour.precipitation;
            row.append(time, temperature, condition);
            return row;
        });
        document.getElementById("briefingPreviewPeriods").replaceChildren(...rows);
        const sources = details.filter(row => row.text && row.text !== row.highlight);
        briefingPreviewStyle.replaceChildren(...sources.flatMap(sourceTerms));
        briefingPreviewStyle.closest("details").hidden = !sources.length && !(rows.length && letter?.hourlyNotice);
        briefingPreviewAction.textContent = rows.length ? letter?.hourlyNotice || "" : "";
        if (!rows.length && letter?.hourlyNotice) {
            document.getElementById("briefingPreviewPeriods").textContent = letter.hourlyNotice;
        }
    }

    function firstExpectedHour() {
        return forecastDayOffset ? 0 : Math.ceil(koreaDateTimeParts(new Date()).minutes / 60);
    }

    function renderWeatherLetter() {
        const hasData = dailyForecast || hourlyForecastHours.length;
        const dayContext = dailyForecast || {dayLabel: ["오늘", "내일", "모레"][forecastDayOffset]};
        const letter = WeatherLetter.build(dayContext, hourlyForecastHours, {formatTemperature, startHour: firstExpectedHour()});
        document.getElementById("weatherLetterHeadline").textContent = hasData ? letter.headline : "예보 자료를 불러오지 못했어요";
        document.getElementById("weatherLetterRange").textContent = letter.range;
        document.getElementById("weatherLetterRain").textContent = letter.rain;
        document.getElementById("weatherLetterAir").textContent = letter.air;
    }

    function formatScore(value) {
        const number = Number(value);
        return value !== null && value !== undefined && Number.isFinite(number) && number >= 0 ? `${number}점` : "자료 없음";
    }

    function formatTemperature(value, withUnit = true) {
        const number = Number.parseFloat(String(value).replace(/[^0-9.+-]/g, ""));
        if (!Number.isFinite(number)) return "-";
        const converted = temperatureUnit === "F" ? (number * 9 / 5) + 32 : number;
        const rounded = Math.abs(converted - Math.round(converted)) < 0.05
            ? String(Math.round(converted)) : converted.toFixed(1);
        return withUnit ? `${rounded}°${temperatureUnit}` : rounded;
    }

    function formatTemperatureText(value) {
        if (value === null || value === undefined) return "-";
        return String(value).replace(/(-?\d+(?:\.\d+)?)\s*°C/g,
            (_, number) => formatTemperature(number));
    }

    function setHeroTemperature(value) {
        const formatted = formatTemperature(value);
        const match = /^(-?\d+(?:\.\d+)?)(°[CF])$/.exec(formatted);
        if (!match) { heroWeatherTemperature.textContent = formatted; return; }
        const number = document.createElement("span");
        number.className = "weather-temperature-number";
        number.textContent = match[1];
        const unit = document.createElement("span");
        unit.className = "weather-temperature-unit";
        unit.textContent = match[2];
        heroWeatherTemperature.replaceChildren(number, unit);
    }

    function updateDataFreshness(value, fallback = false) {
        if (!value || value === "-") {
            dataFreshness.textContent = "자료 조회 시각 미확인";
            return;
        }
        dataFreshness.textContent = [
            currentObservation && (currentObservation.fallback ? "이전 관측" : "관측") + " 조회 " + formatIssuedAt(currentObservation.fetchedAt),
            dailyForecast && (usingSnapshot || dailyForecast.morning?.fallbackData ? "이전 예보" : "예보") +
                " 조회 " + formatIssuedAt(dailyForecast.morning?.dataFetchedAt),
            dailyForecast?.morning?.rangeSource && dailyForecast.morning.rangeSource.fields + " 조회 " +
                formatIssuedAt(dailyForecast.morning.rangeSource.fetchedAt)
        ].filter(Boolean).join(" · ") || (fallback ? "이전 자료 조회 " : "자료 조회 ") + formatIssuedAt(value);
    }

    function showSnapshotNote(message = "네트워크가 지연되어 저장된 마지막 예보를 보여드려요.") {
        snapshotNote.textContent = message;
        snapshotNote.classList.add("visible");
    }

    function hideSnapshotNote() {
        snapshotNote.textContent = "";
        snapshotNote.classList.remove("visible");
    }

    function snapshotLocationKey(location, dayOffset) {
        return `${WeatherWorkspace.locationKey(location)}:${WeatherWorkspace.koreaDate(dayOffset)}`;
    }

    function snapshotProfile() {
        return [document.getElementById("temperatureSensitivity").value, document.getElementById("activityType").value].join("/");
    }

    function saveWeatherSnapshot(location, dayOffset, forecast) {
        if (forecast.morning?.fallbackData) return;
        try {
            const snapshots = JSON.parse(localStorage.getItem(snapshotKey) || "{}");
            snapshots[snapshotLocationKey(location, dayOffset)] = {
                savedAt: new Date().toISOString(),
                profile: snapshotProfile(),
                location,
                forecast
            };
            const entries = Object.entries(snapshots).slice(-6);
            localStorage.setItem(snapshotKey, JSON.stringify(Object.fromEntries(entries)));
        } catch (error) {
            // A full localStorage should never prevent current weather rendering.
        }
    }

    function readWeatherSnapshot(location, dayOffset) {
        try {
            const snapshots = JSON.parse(localStorage.getItem(snapshotKey) || "{}");
            const snapshot = snapshots[snapshotLocationKey(location, dayOffset)];
            if (!WeatherWorkspace.validSnapshot(snapshot, location, dayOffset)) return null;
            // A yesterday "tomorrow" summary has the wrong labels even on the right forecast date.
            if (WeatherWorkspace.koreaDate(0, Date.parse(snapshot.savedAt)) !== localDateValue()) return null;
            if (snapshot.profile !== snapshotProfile()) return null;
            return snapshot;
        } catch (error) {
            return null;
        }
    }

    function cloneJson(value) {
        if (typeof structuredClone === "function") return structuredClone(value);
        return JSON.parse(JSON.stringify(value));
    }

    function apiCacheTtl(url) {
        if (url.includes("/api/locations/")) return 180_000;
        if (url.includes("/api/weather/")) return 30_000;
        if (url.includes("/api/routes/")) return 120_000;
        return 15_000;
    }

    async function requestJson(url, {fallbackMessage = "요청을 처리하지 못했습니다.", key, forceRefresh = false} = {}) {
        // Browser HTTP cache and memory cache must both turn over at Korean midnight.
        const requestUrl = url.includes("/api/weather/")
            ? `${url}${url.includes("?") ? "&" : "?"}forecastDate=${WeatherWorkspace.koreaDate()}` : url;
        const pending = key && requestControllers.get(key);
        if (pending && !pending.signal.aborted) {
            if (!forceRefresh && pending.url === requestUrl) return cloneJson(await pending.result);
            pending.abort();
        }
        const cached = apiCache.get(requestUrl);
        if (!forceRefresh && cached && cached.expiresAt > Date.now()) return cloneJson(cached.payload);

        const controller = new AbortController();
        const timeoutMs = url.includes("/api/locations/") ? 10000 : 20000;
        let timedOut = false;
        const timeout = window.setTimeout(() => {
            timedOut = true;
            controller.abort();
        }, timeoutMs);
        async function readResponse() {
            try {
                const response = await fetch(requestUrl, {
                    signal: controller.signal,
                    cache: forceRefresh ? "no-store" : "default",
                    headers: {Accept: "application/json"}
                });
                const payload = await response.json().catch(() => null);
                if (controller.signal.aborted) throw new DOMException("중단됨", "AbortError");
                if (!response.ok || !payload || typeof payload !== "object") {
                    const error = new Error(getApiError(payload, fallbackMessage, response.status));
                    error.status = response.status;
                    error.requestId = response.headers.get("X-Request-Id");
                    throw error;
                }
                const fallback = (Array.isArray(payload) && (!payload.length || payload.some(item => item.partial || item.localFallback))) ||
                    payload.fallback || payload.provenance?.fallback || payload.morning?.fallbackData
                    || payload.status === "UNAVAILABLE" || payload.morning?.airQualityStatus === "UNAVAILABLE";
                if (!fallback && !url.includes("/mail-preview")) {
                    apiCache.set(requestUrl, {payload, expiresAt: Date.now() + apiCacheTtl(url)});
                    if (apiCache.size > 40) apiCache.delete(apiCache.keys().next().value);
                }
                return payload;
            } catch (error) {
                if (timedOut) throw new Error("응답 시간이 길어졌어요. 다시 시도해주세요.");
                throw error;
            } finally {
                window.clearTimeout(timeout);
                if (key && requestControllers.get(key)?.signal === controller.signal) requestControllers.delete(key);
            }
        }
        const result = readResponse();
        if (key) requestControllers.set(key, {url: requestUrl, signal: controller.signal, abort: () => controller.abort(), result});
        return cloneJson(await result);
    }

    function localDateValue(dayOffset = 0) {
        return WeatherWorkspace.koreaDate(dayOffset);
    }

    function updateDateInputs(reset = false) {
        const nextHour = Math.floor(koreaDateTimeParts(new Date()).minutes / 60) + 2;
        for (const id of ["decisionDate", "routeDate"]) {
            const input = document.getElementById(id);
            input.min = localDateValue();
            input.max = localDateValue(2);
            if (reset || !input.value || input.value < input.min) {
                input.value = localDateValue(nextHour >= 24 ? 1 : 0);
                document.getElementById(id === "decisionDate" ? "decisionTime" : "routeTime").value =
                    String(nextHour % 24).padStart(2, "0") + ":00";
                if (!reset && id === "routeDate") invalidateRoute();
            }
        }
    }
    updateDateInputs(true);

    function refreshVisibleForecast(resumed = false) {
        if (document.hidden) return;
        const today = localDateValue();
        if (today !== currentKoreanDate) {
            currentKoreanDate = today;
            apiCache.clear();
            updateDateInputs();
            if (document.getElementById("weatherCompareDialog").open) locationComparison.open();
            if (document.getElementById("hourDetailDialog").open) hourDetailDialog.close();
            if (briefingPreviewDialog.open) briefingPreviewDialog.close();
            selectForecastDay(0, {forceRefresh: true});
            if (subscriptionRecord) loadDeliveryOverview();
            return;
        }
        if (!selectedLocation || !lastForecastRequest || document.querySelector("dialog[open]")) return;
        const now = Date.now();
        const last = lastForecastRequest;
        const newInterval = last.startHour !== firstExpectedHour();
        // The server switches to the new KMA run at 02:10 KST, then every three hours.
        const issue = stamp => Math.floor((koreaDateTimeParts(new Date(stamp)).minutes - 130) / 180);
        if (newInterval || issue(last.at) !== issue(now) || (resumed && now - last.at >= 120_000)) {
            loadWeatherPreview(selectedLocation, {forceRefresh: true});
            if (subscriptionRecord) loadDeliveryOverview();
            return;
        }
        const checked = last.warningsAt ?? last.at;
        const crossed = latestWarnings?.alerts?.some(alert =>
            [alert.appliesFrom, alert.endsAt].some(value => Date.parse(value) > checked && Date.parse(value) <= now));
        if ((crossed || now - checked >= 120_000) && !requestControllers.has("warnings")) {
            loadWarnings(selectedLocation, weatherLoadVersion, true, true, true);
        }
        const observationTime = last.observationAt ?? last.at;
        const observationIssue = stamp => Math.floor((koreaDateTimeParts(new Date(stamp)).minutes - 10) / 60);
        if ((now - observationTime >= 600_000 || observationIssue(observationTime) !== observationIssue(now))
                && !requestControllers.has("current")) {
            last.observationAt = now;
            if (forecastDayOffset === 0) loadCurrentWeather(selectedLocation, {forceRefresh: true});
            if (subscriptionRecord) loadDeliveryOverview();
        }
    }
    document.addEventListener("visibilitychange", () => refreshVisibleForecast(true));
    window.addEventListener("pageshow", event => {
        if (!event.persisted) return;
        if (signedIn) window.location.reload();
        else refreshVisibleForecast(true);
    });
    window.setInterval(() => refreshVisibleForecast(), 30000);

    window.addEventListener("beforeinstallprompt", (event) => {
        event.preventDefault();
        installPrompt = event;
        installApp.hidden = mobileInstall.hidden = false;
    });
    for (const button of [installApp, mobileInstall]) {
        button.addEventListener("click", async () => {
            if (!installPrompt) return;
            const prompt = installPrompt;
            installPrompt = null;
            installApp.hidden = mobileInstall.hidden = true;
            try {
                await prompt.prompt();
            } catch {
                showResult("앱 설치를 열 수 없어요. 브라우저 메뉴에서 홈 화면에 추가를 선택하세요.", false);
            }
        });
    }
    const updateNetworkStatus = () => {
        networkStatus.hidden = navigator.onLine;
    };
    window.addEventListener("online", updateNetworkStatus);
    window.addEventListener("offline", updateNetworkStatus);
    updateNetworkStatus();

    searchButton.addEventListener("click", searchLocations);
    currentLocationButton.addEventListener("click", useCurrentLocation);
    closeLocationSearchButton.addEventListener("click", () => locationSearchDialog.close());
    locationSearchDialog.addEventListener("close", () => {
        if (locationSearchDialog.open) return;
        afterLocation = null;
        routePicker = null;
        mainContent.classList.remove("weather-search-modal-open");
        cancelLocationLookup();
        if (compareSearch) {
            compareSearch = false;
            locationSearchInvoker = null;
            locationComparison.resume(addedComparisonPlace);
            addedComparisonPlace = null;
            return;
        }
        const invoker = locationSearchInvoker;
        locationSearchInvoker = null;
        // Selection continues at the forecast or the requested step. Only a dismissal returns to the opener.
        if (locationSearchDialog.returnValue === "selected") return;
        window.requestAnimationFrame(() => {
            if (document.querySelector("dialog[open]")) return;
            const isVisible = element => element?.isConnected && element.getClientRects().length > 0;
            const locationHeading = document.getElementById("heroWeatherLocation");
            const focusTarget = isVisible(invoker) ? invoker
                : isVisible(locationHeading) ? locationHeading : document.querySelector(".weather-brand");
            focusTarget?.focus({preventScroll: true});
        });
    });
    locationSearchDialog.addEventListener("click", (event) => {
        if (event.target === locationSearchDialog && !locationSearchDialog.hasAttribute("data-inline")) {
            locationSearchDialog.close();
        }
    });
    document.querySelectorAll('a[href="#weatherSearch"]').forEach((link) => {
        link.addEventListener("click", (event) => {
            event.preventDefault();
            afterLocation = null;
            if (!locationSearchDialog.open) locationSearchInvoker = link;
            openLocationSearch();
        });
    });
    function selectForecastDay(offset, options = {}) {
        forecastDayOffset = offset;
        previewPeriod = WeatherLetter.defaultPeriod(offset);
        document.querySelectorAll(".day-tab").forEach(tab => {
            const active = Number(tab.dataset.dayOffset) === offset;
            tab.classList.toggle("selected", active);
            tab.setAttribute("aria-pressed", String(active));
        });
        if (selectedLocation) loadWeatherPreview(selectedLocation, options);
    }
    document.querySelectorAll(".day-tab").forEach(button => {
        button.addEventListener("click", () => selectForecastDay(Number(button.dataset.dayOffset)));
    });
    document.querySelectorAll(".period-tab").forEach((button) => {
        button.addEventListener("click", () => {
            previewPeriod = button.dataset.period;
            document.querySelectorAll(".period-tab").forEach((tab) => {
                tab.classList.toggle("selected", tab === button);
                tab.setAttribute("aria-pressed", String(tab === button));
            });
            if (selectedLocation && dailyForecast) {
                selectPreviewPeriod(previewPeriod);
            } else if (selectedLocation) {
                loadWeatherPreview(selectedLocation);
            }
        });
    });
    useGoOutWindow.addEventListener("click", useRecommendedWindow);
    subscribeGoOutWindow.addEventListener("click", prepareRecommendedAlert);
    shareWeather.addEventListener("click", shareCurrentWeather);
    addPlannerCalendar.addEventListener("click", downloadPlannerCalendar);
    function updateScheduleNote() {
        const forecast = localDateValue(forecastDayOffset);
        function showDates(id, label, value) {
            const note = document.getElementById(id);
            const groups = ["상단 예보 " + forecast, label + " " + (value || "미선택"), "한국 시간"];
            note.replaceChildren();
            groups.forEach((text, index) => {
                const group = document.createElement("span");
                group.textContent = text;
                if (index > 0) note.append(" ");
                note.append(group);
            });
        }
        showDates("routeDateNote", "출발일", document.getElementById("routeDate").value);
        showDates("scheduleDateNote", "외출일", decisionDate.value);
    }
    function invalidateDecision() {
        loadWeatherDecision.requestVersion = (loadWeatherDecision.requestVersion || 0) + 1;
        requestControllers.get("decision")?.abort();
        decisionWindow.setAttribute("aria-busy", "false");
        decisionResult.hidden = true;
        decisionBasis.open = false;
        decisionBasis.hidden = true;
        decisionScoreRows.replaceChildren();
        decisionError.hidden = true;
        weatherDecisionData = null;
        addDecisionCalendar.disabled = true;
        loadDecisionWindowButton.disabled = false;
        loadDecisionWindowButton.textContent = "최적 시간 찾기";
        updateScheduleNote();
    }
    for (const input of [decisionDate,decisionTime,decisionDuration,decisionFlex]) {
        input.addEventListener("input", invalidateDecision);
        input.addEventListener("change", invalidateDecision);
    }
    const routeFields = [
        [routeOrigin, "findOrigin", "출발지"],
        [routeDestination, "findDestination", "목적지"]
    ];
    for (const [field, buttonId, label] of routeFields) {
        field.addEventListener("input", () => {
            routeChoices.delete(field);
            delete field.dataset.suggested;
            document.getElementById(field.id + "Info").textContent = "";
        });
        const button = document.getElementById(buttonId);
        button.addEventListener("click", () => {
            routePicker = field;
            locationSearchInvoker = button;
            openLocationSearch();
            locationSearchHeading.textContent = label + " 찾기";
            locationSearchIntro.textContent = "장소를 고르면 경로로 돌아가요. 상단 예보는 유지됩니다.";
            locationQuery.value = routeChoices.get(field)?.query || field.value.trim();
            syncLocationSearchControls();
            if (locationQuery.value) searchLocations({suggest: true});
        });
        field.addEventListener("keydown", event => {
            if (event.key !== "Enter" || event.isComposing || event.keyCode === 229) return;
            event.preventDefault();
            button.click();
        });
    }
    document.querySelector(".route-form").addEventListener("input", invalidateRoute);
    document.querySelector(".route-form").addEventListener("change", invalidateRoute);
    loadDecisionWindowButton.addEventListener("click", loadWeatherDecision);
    advancedWeatherTools?.addEventListener("toggle", () => {
        if (!advancedWeatherTools.open || !selectedLocation) return;
        decisionWindow.hidden = false;
        if (!weatherPlannerData && weatherPlanner.getAttribute("aria-busy") !== "true") {
            loadWeatherPlanner(selectedLocation, {loadVersion: weatherLoadVersion});
        }
    });
    addDecisionCalendar.addEventListener("click", downloadDecisionCalendar);
    loadRouteBriefingButton.addEventListener("click", loadRouteBriefing);
    favoriteLocationButton.addEventListener("click", toggleSavedLocation);
    refreshWeatherButton.addEventListener("click", () => {
        if (selectedLocation) loadWeatherPreview(selectedLocation, {forceRefresh: true});
        else showResult("먼저 날씨를 확인할 위치를 선택해주세요.", false);
    });
    unitToggle.addEventListener("click", toggleTemperatureUnit);
    const displayOptions = document.querySelector(".weather-display-options");
    document.addEventListener("focusin", event => {
        for (const menu of document.querySelectorAll(".place-switcher[open], .weather-display-options[open]")) {
            if (!menu.contains(event.target)) menu.open = false;
        }
    });
    displayOptions.addEventListener("keydown", (event) => {
        if (event.key === "Escape" && displayOptions.open) {
            displayOptions.open = false;
            displayOptions.querySelector("summary").focus();
            event.stopPropagation();
        }
    });
    themeToggle.addEventListener("click", toggleTheme);
    previewBriefingButton.addEventListener("click", openBriefingPreview);
    closeBriefingPreviewButton.addEventListener("click", () => briefingPreviewDialog.close());
    briefingPreviewDialog.addEventListener("click", (event) => {
        if (event.target === briefingPreviewDialog) briefingPreviewDialog.close();
    });
    let expandedForPrint = false;
    window.addEventListener("beforeprint", () => {
        if (hourlyForecastExpanded || hourlyForecastHours.length <= initialHourlyForecastCount) return;
        expandedForPrint = true;
        hourlyForecastExpanded = true;
        renderHourlyForecastItems();
    });
    window.addEventListener("afterprint", () => {
        if (!expandedForPrint) return;
        expandedForPrint = false;
        hourlyForecastExpanded = false;
        renderHourlyForecastItems();
    });
    printWeatherButton.addEventListener("click", () => window.print());
    openSubscribeNav.addEventListener("click", (event) => {
        event.preventDefault();
        openSubscriptionPanel();
    });
    openSubscribeMobile.addEventListener("click", openSubscriptionPanel);
    const subscriptionIntro = document.getElementById("subscriptionIntro");
    const subscriptionReviewDialog = document.getElementById("confirmSubscription");
    const signupForm = document.getElementById("subscribeForm");
    let subscriptionRecord = null;
    let subscriptionLoadVersion = 0;
    let deliveryLoadVersion = 0;
    document.getElementById("startMail").addEventListener("click", () => openSubscriptionPanel());
    document.getElementById("changeSubscriptionPlace").addEventListener("click", () => {
        afterLocation = openSubscriptionPanel;
        openLocationSearch();
    });
    document.getElementById("introPreview").addEventListener("click", () => {
        subscriptionIntro.close();
        openBriefingPreview();
    });
    document.getElementById("retryPreview").addEventListener("click", openBriefingPreview);
    document.getElementById("subscribePreview").addEventListener("click", () => {
        briefingPreviewDialog.close();
        openSubscriptionPanel();
    });
    briefingPreviewDialog.addEventListener("close", () => {
        if (briefingPreviewDialog.open) return;
        mailPreviewSequence++;
        briefingPreviewDialog.setAttribute("aria-busy", "false");
        requestControllers.get("mail-preview")?.abort();
        mailPreviewData = null;
        document.getElementById("retryPreview").hidden = true;
    });
    subscribeDrawer.querySelector("summary").addEventListener("click", event => {
        if (!subscribeDrawer.open) {
            event.preventDefault();
            openSubscriptionPanel();
        }
    });
    subscriptionIntro.querySelector(".subscription-login-action").addEventListener("click", saveSubscriptionDraft);
    document.querySelectorAll("[data-logout]").forEach(link => link.addEventListener("click", () => {
        clearChallenge();
        signupForm.reset();
        document.getElementById("subscriptionReview").replaceChildren();
    }));
    document.getElementById("closeSubscriptionIntro").addEventListener("click", () => subscriptionIntro.close());
    subscriptionIntro.addEventListener("click", (event) => {
        if (event.target === subscriptionIntro) subscriptionIntro.close();
    });
    openWeatherMobile.addEventListener("click", () => {
        afterLocation = null;
        if (!selectedLocation) return openLocationSearch();
        selectForecastDay(0, {forceRefresh: true});
        heroWeatherLocation.focus({preventScroll: true});
        heroWeatherCard.scrollIntoView({block: "start"});
    });
    toggleHourlyForecastButton.addEventListener("click", () => {
        hourlyForecastExpanded = !hourlyForecastExpanded;
        renderHourlyForecastItems();
        if (!hourlyForecastExpanded) hourlyTrack.parentElement.scrollLeft = 0;
    });
    clearLocationQueryButton.addEventListener("click", () => {
        cancelLocationLookup();
        locationQuery.value = "";
        syncLocationSearchControls();
        locationResults.replaceChildren();
        locationMeta.textContent = selectedLocation
            ? `현재 선택한 지역: ${selectedLocation.locationName}`
            : "동네나 역 이름을 검색해 보세요. 현재 위치는 직접 눌렀을 때만 확인해요.";
        searchResult.textContent = "";
        searchResult.className = "result";
        if (!selectedLocation) {
            heroWeatherCard.hidden = true;
            weatherPreview.hidden = true;
            mainContent.classList.remove("has-weather-location");
            locationSearchDialog.setAttribute("data-inline", "true");
            if (!locationSearchDialog.open) locationSearchDialog.show();
        }
        searchButton.disabled = false;
        searchButton.textContent = "검색";
        locationQuery.focus();
    });
    locationQuery.addEventListener("keydown", (event) => {
        if (event.isComposing || event.keyCode === 229) return;
        // In a modal an explicit dismissal takes precedence over clearing type=search.
        if (event.key === "Escape" && !locationSearchDialog.hasAttribute("data-inline")) {
            event.preventDefault();
            locationSearchDialog.close();
            return;
        }
        if (event.key === "ArrowDown" && locationResults.firstElementChild) {
            event.preventDefault();
            locationResults.firstElementChild.focus();
        }
        if (event.key === "Enter") {
            event.preventDefault();
            searchLocations();
        }

    });
    function cancelLocationLookup() {
        clearTimeout(autocompleteTimer);
        locationSearchVersion += 1;
        requestControllers.get("locations")?.abort();
        requestControllers.get("coordinates")?.abort();
        searchButton.disabled = false;
        searchButton.textContent = "검색";
        currentLocationButton.disabled = false;
        currentLocationButton.textContent = "현재 위치";
    }
    function queueSuggestions(event) {
        cancelLocationLookup();
        syncLocationSearchControls();
        searchResult.textContent = "";
        searchResult.className = "result";
        locationResults.replaceChildren();
        locationMeta.textContent = locationQuery.value.trim()
            ? "지역·주소·역 이름으로 찾을 수 있어요." : "현재 위치를 누르면 좌표를 카카오에 보내 지역명을 확인해요.";
        if (!event.isComposing && locationQuery.value.trim().length >= 2) {
            autocompleteTimer = setTimeout(() => searchLocations({suggest: true}), 300);
        }
    }
    locationQuery.addEventListener("input", queueSuggestions);
    locationQuery.addEventListener("compositionend", queueSuggestions);
    locationResults.addEventListener("keydown", event => {
        if (!["ArrowDown", "ArrowUp"].includes(event.key)) return;
        event.preventDefault();
        if (event.key === "ArrowDown") event.target.nextElementSibling?.focus();
        else (event.target.previousElementSibling || locationQuery).focus();
    });
    function syncLocationSearchControls() {
        const hasQuery = Boolean(locationQuery.value.trim());
        clearLocationQueryButton.disabled = !hasQuery;
        locationSearchControls.classList.toggle("has-query", hasQuery);
    }
    syncLocationSearchControls();

    function openLocationSearch() {
        locationSearchDialog.returnValue = "";
        const queryLabel = routePicker ? (routePicker === routeOrigin ? "출발지" : "목적지")
            : compareSearch ? "비교할 지역" : "날씨를 볼 지역";
        locationQuery.setAttribute("aria-label", queryLabel);
        if (!locationSearchDialog.open && !locationSearchInvoker
            && document.activeElement instanceof HTMLElement && document.activeElement !== document.body) {
            locationSearchInvoker = document.activeElement;
        }
        if (selectedLocation) {
            locationQuery.value = "";
            syncLocationSearchControls();
            locationResults.replaceChildren();
            locationMeta.textContent = routePicker ? "지역·주소·역 이름으로 찾을 수 있어요."
                : `지금 보고 있는 곳 · ${selectedLocation.locationName}`;
            searchResult.textContent = "";
            searchResult.className = "result";
            locationSearchHeading.textContent = compareSearch ? "비교할 지역 추가" : "다른 지역 검색";
            locationSearchIntro.textContent = compareSearch ? "선택하면 같은 날짜와 시각으로 돌아가요." : "지역·주소·역 이름으로 검색하세요.";
            locationSearchDialog.removeAttribute("data-inline");
            if (!locationSearchDialog.open) {
                mainContent.classList.add("weather-search-modal-open");
                locationSearchDialog.showModal();
            }
        } else {
            locationSearchHeading.textContent = "어느 동네 날씨가 궁금하세요?";
            locationSearchIntro.textContent = "지역·주소·역 이름으로 기온과 비·눈 예보를 확인하세요.";
            locationSearchDialog.setAttribute("data-inline", "true");
            if (!locationSearchDialog.open) locationSearchDialog.show();
        }
        if (!selectedLocation) {
            locationSearchDialog.scrollIntoView({
                behavior: window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth",
                block: "center"
            });
        }
        window.requestAnimationFrame(() => locationQuery.focus({preventScroll: true}));
    }

    document.getElementById("temperatureSensitivity").addEventListener("change", () => {
        savePreferences();
        reloadPreviewIfReady();
    });
    document.getElementById("activityType").addEventListener("change", () => {
        savePreferences();
        reloadPreviewIfReady();
    });
    renderFavoriteLocations();

    let emailVerificationToken = "";
    let verificationRequestedEmail = "";
    let verificationResendTimer = null;
    let verificationResendUntil = 0;
    let verificationExpiresAt = 0;
    let expiryTimer;
    let verificationRequestInFlight = false;
    let verificationVersion = 0;
    const verificationResendCooldownSeconds = 30;
    restoreEmailVerificationFromUrl();
    updateVerificationRequestButton();
    updateSubscriptionSubmitState();
    emailInput.addEventListener("input", () => {
        verificationVersion += 1;
        window.clearTimeout(expiryTimer);
        verificationExpiresAt = 0;
        try { sessionStorage.removeItem(subscriptionDraftKey); } catch { /* storage may be blocked */ }
        if (!emailVerificationToken && !verificationRequestedEmail) return;
        emailVerificationToken = "";
        emailVerificationTokenInput.value = "";
        verificationRequestedEmail = "";
        emailVerificationCodeInput.value = "";
        emailVerificationCodeInput.disabled = false;
        emailVerificationCodeInput.classList.remove("has-success", "has-error");
        confirmEmailVerificationButton.disabled = true;
        confirmEmailVerificationButton.textContent = "번호 확인";
        emailVerificationCodePanel.hidden = true;
        setEmailVerificationState("이메일이 바뀌었어요. 변경한 주소로 인증번호를 다시 받아주세요.", "error");
        updateVerificationRequestButton();
        updateSubscriptionSubmitState();
    });

    emailVerificationCodeInput.addEventListener("input", () => {
        emailVerificationCodeInput.value = emailVerificationCodeInput.value.replace(/[^0-9]/g, "").slice(0, 6);
        const ready = !verificationRequestInFlight && emailVerificationCodeInput.value.length === 6;
        confirmEmailVerificationButton.disabled = !ready || Boolean(emailVerificationToken);
        emailVerificationCodeInput.classList.remove("has-error");
        emailVerificationCodeInput.setAttribute("aria-invalid", "false");
    });

    requestEmailVerificationButton.addEventListener("click", async () => {
        subscriptionResult.className = "result subscription-result";

        const email = emailInput.value.trim().toLowerCase();
        if (!email || !emailInput.validity.valid) {
            setEmailVerificationState("올바른 이메일 주소를 입력해주세요. 예: name@example.com", "error");
            emailInput.focus();
            return;
        }

        if (verificationResendUntil > Date.now()) {
            updateVerificationRequestButton();
            setEmailVerificationState("잠시만 기다려주세요. 보안을 위해 인증번호 재전송 간격을 두고 있어요.", "pending");
            return;
        }

        if (!signedIn) return openSubscriptionPanel();
        const requestVersion = ++verificationVersion;
        verificationRequestInFlight = true;
        window.clearTimeout(expiryTimer);
        verificationExpiresAt = 0;
        document.getElementById("emailVerificationCodeHint").textContent = "새 번호를 요청하고 있어요.";
        requestEmailVerificationButton.disabled = true;
        requestEmailVerificationButton.textContent = "인증번호 보내는 중";
        emailVerificationToken = "";
        emailVerificationTokenInput.value = "";
        verificationRequestedEmail = email;
        emailVerificationCodeInput.value = "";
        emailVerificationCodeInput.disabled = true;
        emailVerificationCodeInput.classList.remove("has-success", "has-error");
        emailVerificationCodeInput.setAttribute("aria-invalid", "false");
        confirmEmailVerificationButton.disabled = true;
        confirmEmailVerificationButton.textContent = "번호 확인";
        emailVerificationCodePanel.hidden = false;
        updateSubscriptionSubmitState();
        try {
            const response = await accountFetch("/api/users/email-verification/request", {
                method: "POST",
                headers: {"Content-Type": "application/json", Accept: "application/json"},
                body: JSON.stringify({email})
            });
            const data = await response.json().catch(() => ({}));
            if (requestVersion !== verificationVersion || emailInput.value.trim().toLowerCase() !== email) return;
            if (!response.ok) {
                const error = new Error(getApiError(data, "인증번호를 보내지 못했습니다.", response.status));
                error.status = response.status;
                error.retryAfterSeconds = Number(response.headers.get("Retry-After") || 0);
                throw error;
            }
            emailVerificationCodeInput.disabled = false;
            setEmailVerificationState(data.message || "인증번호를 보냈어요. 메일에서 6자리 번호를 확인해주세요.", "pending");
            startVerificationResendCooldown(verificationResendCooldownSeconds);
            markVerificationExpiry(Date.parse(data.expiresAtKst) || Date.now() + 15 * 60_000);
            saveSubscriptionDraft();
            emailVerificationCodeInput.focus();
        } catch (error) {
            if (requestVersion !== verificationVersion) return;
            if (error?.status === 429 && Number.isFinite(error.retryAfterSeconds) && error.retryAfterSeconds > 0) {
                startVerificationResendCooldown(Math.min(300, Math.max(1, error.retryAfterSeconds)));
            }
            if (!error.status || error.status === 429 || error.status >= 500) {
                // A response can be lost after a new challenge has already been committed.
                const pending = await accountFetch("/api/users/me/verification", {cache:"no-store"})
                    .then(res => res.ok && res.status !== 204 ? res.json() : null).catch(() => null);
                if (requestVersion !== verificationVersion) return;
                const until = Date.parse(pending?.expiresAtKst);
                if (pending?.email?.toLowerCase() === email && until > Date.now()) {
                    emailVerificationCodeInput.disabled = false;
                    setEmailVerificationState("유효한 인증 요청이 있어요. 가장 최근 메일의 번호를 입력해주세요.", "pending");
                    markVerificationExpiry(until);
                    saveSubscriptionDraft();
                    emailVerificationCodeInput.focus();
                    return;
                }
            }
            verificationRequestedEmail = "";
            emailVerificationCodePanel.hidden = true;
            saveSubscriptionDraft();
            setEmailVerificationState(getNetworkError(error, "인증번호 요청 중 연결이 끊겼어요."), "error");
        } finally {
            verificationRequestInFlight = false;
            updateVerificationRequestButton();
        }
    });

    confirmEmailVerificationButton.addEventListener("click", async () => {
        const email = emailInput.value.trim().toLowerCase();
        const code = emailVerificationCodeInput.value.trim();
        if (email !== verificationRequestedEmail) {
            setEmailVerificationState("이메일이 바뀌었어요. 변경한 주소로 인증번호를 다시 받아주세요.", "error");
            emailInput.focus();
            return;
        }
        if (!/^\d{6}$/.test(code)) {
            emailVerificationCodeInput.classList.add("has-error");
            emailVerificationCodeInput.setAttribute("aria-invalid", "true");
            setEmailVerificationState("인증번호 6자리를 입력해주세요.", "error");
            emailVerificationCodeInput.focus();
            return;
        }

        const requestVersion = ++verificationVersion;
        confirmEmailVerificationButton.disabled = true;
        confirmEmailVerificationButton.textContent = "확인 중";
        try {
            const response = await accountFetch("/api/users/email-verification/confirm", {
                method: "POST",
                headers: {"Content-Type": "application/json", Accept: "application/json"},
                body: JSON.stringify({email, code})
            });
            const data = await response.json().catch(() => ({}));
            if (requestVersion !== verificationVersion || emailInput.value.trim().toLowerCase() !== email || emailVerificationCodeInput.value !== code) return;
            if (!response.ok) throw new Error(getApiError(data, "인증번호가 맞지 않습니다.", response.status));
            // The code is the one-time credential consumed by /subscribe.
            emailVerificationToken = code;
            emailVerificationTokenInput.value = code;
            emailVerificationCodeInput.disabled = true;
            emailVerificationCodeInput.classList.remove("has-error");
            emailVerificationCodeInput.classList.add("has-success");
            emailVerificationCodeInput.setAttribute("aria-invalid", "false");
            confirmEmailVerificationButton.textContent = "인증 완료";
            setEmailVerificationState(data.message || "이메일 인증이 완료됐어요. 이제 구독을 시작할 수 있어요.", "verified");
            const displayName = document.getElementById("name");
            if (!displayName.value.trim()) displayName.focus();
            updateSubscriptionSubmitState();
        } catch (error) {
            if (requestVersion !== verificationVersion) return;
            const message = getNetworkError(error, "인증번호 확인 중 연결이 끊겼어요.");
            const challengeClosed = /(횟수를 초과|모두 사용|만료|이미 구독에 사용)/.test(message);
            confirmEmailVerificationButton.disabled = challengeClosed || emailVerificationCodeInput.value.length !== 6;
            confirmEmailVerificationButton.textContent = challengeClosed ? "새 번호 받기" : "번호 확인";
            if (challengeClosed) {
                emailVerificationCodeInput.disabled = true;
            }
            emailVerificationCodeInput.classList.add("has-error");
            emailVerificationCodeInput.setAttribute("aria-invalid", "true");
            setEmailVerificationState(message, "error");
            updateSubscriptionSubmitState();
        }
    });

    let submissionInFlight = false;
    let managing = false;
    const subscriptionSlots = [
        ["morning", "아침"], ["afternoon", "점심"], ["evening", "저녁"]
    ];
    function markInvalid(input, messageId) {
        if (!input) return;
        const labels = new Set((input.getAttribute("aria-describedby") || "").split(/\s+/).filter(Boolean));
        labels.add(messageId);
        input.setAttribute("aria-invalid", "true");
        input.setAttribute("aria-describedby", [...labels].join(" "));
        input.dataset.errorMessageId = messageId;
        input.focus();
    }
    function clearInvalid(input) {
        const id = input?.dataset?.errorMessageId;
        if (!id) return;
        delete input.dataset.errorMessageId;
        input.removeAttribute("aria-invalid");
        const labels = (input.getAttribute("aria-describedby") || "").split(/\s+/).filter(name => name && name !== id);
        if (labels.length) input.setAttribute("aria-describedby", labels.join(" "));
        else input.removeAttribute("aria-describedby");
    }
    document.addEventListener("input", event => clearInvalid(event.target));

    function validateDeliveryTimes(manage) {
        const selected = new Map();
        const report = (field, message) => {
            if (!manage) document.querySelector(".subscription-options").open = true;
            (manage ? showManagerResult : showSubscriptionResult)(message, false);
            markInvalid(field, manage ? "managerResult" : subscriptionResult.id);
            return false;
        };
        for (const [slot, label] of subscriptionSlots) {
            const id = manage ? "manage" + slot[0].toUpperCase() + slot.slice(1) : slot;
            if (!document.getElementById(id + (manage ? "" : "Enabled")).checked) continue;
            const field = document.getElementById(id + "Time");
            if (!field.value) return report(field, label + " 메일을 받을 시각을 입력해주세요.");
            if (selected.has(field.value)) {
                return report(field, selected.get(field.value) + "·" + label + " 메일 시각이 같아요. 다른 시각을 선택해주세요.");
            }
            selected.set(field.value, label);
        }
        return selected.size > 0 || report(document.getElementById(manage ? "manageMorning" : "morningEnabled"),
            "정기 메일을 받을 시간을 하나 이상 선택해주세요.");
    }
    function scheduleText() {
        const parts = subscriptionSlots.map(([slot, label]) => {
            if (!document.getElementById(slot + "Enabled").checked) return "";
            return label + " " + (document.getElementById(slot + "Time").value || "시각 미선택");
        });
        document.getElementById("scheduleSummary").textContent =
            (parts.filter(Boolean).join(" · ") || "받을 시간을 선택해주세요") + " · 한국 시간";
    }
    signupForm.addEventListener("change", scheduleText);
    function nextRegularDelivery(slot, time, now = koreaDateTimeParts(new Date())) {
        const alreadyProcessed = subscriptionRecord?.processedToday?.includes(slot) &&
            (!subscriptionRecord.processedOn || subscriptionRecord.processedOn === now.date);
        const date = !alreadyProcessed && timeToMinutes(time) > now.minutes ? now.date : localDateValue(1);
        return date + " " + time;
    }

    function firstRegularDelivery(payload) {
        const now = koreaDateTimeParts(new Date());
        return subscriptionSlots.filter(([slot]) => payload[slot + "Enabled"])
            .map(([slot]) => nextRegularDelivery(slot, payload[slot + "Time"], now)).sort()[0];
    }

    function confirmSubscription(payload) {
        const fields = document.getElementById("subscriptionReview");
        fields.replaceChildren();
        const upcoming = firstRegularDelivery(payload);
        const alerts = [
            ["rain", "비·눈"], ["temperature", "기온"], ["airQuality", "대기질"], ["wind", "강풍"]
        ]
            .filter(([key]) => payload[key + "AlertEnabled"]).map(([,label]) => label);
        for (const [label, value] of [
            ["수신 지역", payload.locationName],
            ["수신 주소", payload.email],
            ["첫 브리핑", subscriptionRecord ? "기존 구독은 정기 발송부터" : "신규 구독 직후 1회 발송 요청"],
            ["첫 정기 발송", upcoming + " 예정 · 한국 시간"],
            ["정기 알림", subscriptionSlots.map(([key,name]) => name + " " +
                (payload[key + "Enabled"] ? payload[key + "Time"] : "끔")).join(" · ")],
            ["위험 알림", payload.smartAlertEnabled ? [...alerts, "특보·자외선·꽃가루"].join(" · ") : "끔"]
        ]) {
            const term = document.createElement("dt");
            term.textContent = label;
            const description = document.createElement("dd");
            description.textContent = value;
            fields.append(term, description);
        }
        subscriptionReviewDialog.returnValue = "";
        return new Promise(resolve => {
            subscriptionReviewDialog.addEventListener("close", () => {
                fields.replaceChildren();
                if (subscriptionReviewDialog.returnValue !== "confirm") return resolve(false);
                if (firstRegularDelivery(payload) !== upcoming) {
                    showSubscriptionResult("예정 시간이 지나 첫 정기 발송일이 바뀌었어요. 시간을 다시 확인해주세요.", false);
                    return resolve(false);
                }
                resolve(true);
            }, {once: true});
            subscriptionReviewDialog.showModal();
        });
    }
    document.getElementById("editSubscription").addEventListener("click", () => subscriptionReviewDialog.close());
    document.getElementById("finishSubscription").addEventListener("click", () => subscriptionReviewDialog.close("confirm"));
    document.getElementById("subscribeForm").addEventListener("submit", async (event) => {
        event.preventDefault();
        subscriptionResult.className = "result subscription-result";

        if (!selectedLocation) {
            showSubscriptionResult("1단계가 남았어요 · 먼저 위에서 지역을 검색하고 선택해주세요.", false);
            locationQuery.focus();
            return;
        }

        if (submissionInFlight || subscriptionReviewDialog.open) return;
        if (managing) return showSubscriptionResult("구독 설정을 확인한 뒤 다시 시도해주세요.", false);
        if (!signedIn) return openSubscriptionPanel();
        if (!validateDeliveryTimes(false)) return;
        const nameInput = document.getElementById("name");
        const privacyConsent = document.getElementById("privacyConsent");
        if (!nameInput.value.trim()) {
            showSubscriptionResult("이름을 입력해주세요 · 메일에 표시될 이름이에요.", false);
            nameInput.focus();
            return;
        }
        if (!privacyConsent.checked) {
            showSubscriptionResult("필수 동의가 남아 있어요 · 개인정보 수집·이용 동의를 확인해주세요.", false);
            privacyConsent.focus();
            return;
        }



        const payload = {
            name: document.getElementById("name").value.trim(),
            email: emailInput.value.trim().toLowerCase(),
            verificationCode: emailVerificationCodeInput.value.trim() || null,
            verificationToken: emailVerificationTokenInput.value.trim(),
            locationName: locationContext(selectedLocation),
            latitude: selectedLocation.latitude,
            longitude: selectedLocation.longitude,
            nx: selectedLocation.nx,
            ny: selectedLocation.ny,
            temperatureSensitivity: document.getElementById("temperatureSensitivity").value,
            activityType: document.getElementById("activityType").value,
            morningEnabled: document.getElementById("morningEnabled").checked,
            afternoonEnabled: document.getElementById("afternoonEnabled").checked,
            eveningEnabled: document.getElementById("eveningEnabled").checked,
            morningTime: document.getElementById("morningTime").value || "06:30",
            afternoonTime: document.getElementById("afternoonTime").value || "11:30",
            eveningTime: document.getElementById("eveningTime").value || "18:30",
            smartAlertEnabled: document.getElementById("smartAlertEnabled").checked,
            rainAlertEnabled: document.getElementById("rainAlertEnabled").checked,
            temperatureAlertEnabled: document.getElementById("temperatureAlertEnabled").checked,
            airQualityAlertEnabled: document.getElementById("airQualityAlertEnabled").checked,
            windAlertEnabled: document.getElementById("windAlertEnabled").checked,
            subscriptionSource,
            privacyConsent: document.getElementById("privacyConsent").checked
        };

        if (!payload.email) {
            showSubscriptionResult("이메일 주소를 입력해주세요.", false);
            emailInput.focus();
            submitButton.disabled = false;
            updateSubscriptionSubmitState();
            return;
        }
        if (!emailVerificationToken) {
            showSubscriptionResult("이메일 인증이 아직 안 됐어요 · 받은 메일의 6자리 인증번호를 입력하고 확인해주세요.", false);
            emailVerificationCodeInput.focus();
            submitButton.disabled = false;
            updateSubscriptionSubmitState();
            return;
        }

        if (!await confirmSubscription(payload)) return;
        if (managing || payload.email !== emailInput.value.trim().toLowerCase() || payload.locationName !== locationContext(selectedLocation)
                || !emailVerificationToken) {
            showSubscriptionResult("입력 내용이 바뀌었어요. 구독 내용을 다시 확인하세요.", false);
            return;
        }
        submissionInFlight = true;
        submitButton.disabled = true;
        submitButton.textContent = "구독 처리 중";
        try {
            const response = await accountFetch("/api/users/subscribe", {
                method: "POST",
                headers: {"Content-Type": "application/json"},
                body: JSON.stringify(payload)
            });

            const data = await response.json().catch(() => ({}));
            if (!response.ok) throw new Error(getApiError(data, "구독 처리에 실패했습니다.", response.status));

            showSubscriptionResult(data.message || "구독이 완료됐어요 · 선택한 시간에 날씨를 보내드릴게요.", true);
            setEmailVerificationState("이메일 인증이 확인됐어요. 이 주소로 날씨를 보내드릴게요.", "verified");
            emailVerificationToken = "";
            emailVerificationTokenInput.value = "";
            verificationRequestedEmail = "";
            emailVerificationCodeInput.value = "";
            emailVerificationCodeInput.disabled = false;
            emailVerificationCodeInput.classList.remove("has-success", "has-error");
            confirmEmailVerificationButton.disabled = true;
            confirmEmailVerificationButton.textContent = "번호 확인";
            emailVerificationCodePanel.hidden = true;
            subscriptionSource = "direct";
            try { sessionStorage.removeItem(subscriptionDraftKey); } catch { /* Server success remains success. */ }
            if (managerControls) {
                await reflectSubscription(data, data.message || "구독이 저장됐어요.");
                const manager = document.querySelector(".manager-drawer");
                manager.open = true;
                subscribeDrawer.open = false;
                manager.querySelector("summary").focus();
            }
        } catch (error) {
            if (/만료|사용된|이미 구독에 사용/.test(error.message || "")) {
                emailVerificationToken = "";
                emailVerificationTokenInput.value = "";
                emailVerificationCodeInput.disabled = true;
                setEmailVerificationState("새 인증번호를 받아 다시 확인하세요.", "error");
                updateVerificationRequestButton();
            }
            showSubscriptionResult(getNetworkError(error, "처리 결과를 확인하지 못했어요. 내 구독에서 등록 여부를 확인해주세요."), false);
        } finally {
            submissionInFlight = false;
            updateSubscriptionSubmitState();
        }
    });

    function updateSubscriptionSubmitState() {
        const verified = Boolean(emailVerificationTokenInput.value.trim());
        submitButton.disabled = !verified;
        submitButton.textContent = verified ? "구독 내용 확인하기" : "이메일 인증 후 구독 가능";
        if (!verified && emailVerificationCodeInput && verificationRequestedEmail === emailInput.value.trim().toLowerCase()) {
            confirmEmailVerificationButton.disabled = emailVerificationCodeInput.disabled
                || emailVerificationCodeInput.value.length !== 6;
        }
    }

    function updateVerificationRequestButton() {
        const remaining = Math.max(0, Math.ceil((verificationResendUntil - Date.now()) / 1000));
        if (remaining > 0) {
            requestEmailVerificationButton.disabled = true;
            requestEmailVerificationButton.textContent = `${remaining}초 후 다시 받기`;
            return;
        }
        if (verificationResendTimer) {
            window.clearInterval(verificationResendTimer);
            verificationResendTimer = null;
        }
        verificationResendUntil = 0;
        if (!verificationRequestInFlight) {
            requestEmailVerificationButton.disabled = false;
            requestEmailVerificationButton.textContent = verificationRequestedEmail
                ? "인증번호 다시 받기"
                : "인증번호 받기";
        }
    }

    function markVerificationExpiry(expiresAt) {
        window.clearTimeout(expiryTimer);
        verificationExpiresAt = expiresAt;
        if (!Number.isFinite(expiresAt) || expiresAt <= 0) return;
        const hint = document.getElementById("emailVerificationCodeHint");
        const until = new Intl.DateTimeFormat("ko-KR", {
            timeZone: "Asia/Seoul", hour: "2-digit", minute: "2-digit", hourCycle: "h23"
        }).format(expiresAt);
        hint.textContent = "한국 시간 " + until + "까지 유효해요. 새 번호를 받으면 이전 번호는 사용할 수 없어요.";
        const expire = () => {
            if (submissionInFlight || !verificationRequestedEmail || verificationExpiresAt !== expiresAt) return;
            verificationVersion += 1;
            emailVerificationToken = "";
            emailVerificationTokenInput.value = "";
            emailVerificationCodeInput.value = "";
            emailVerificationCodeInput.disabled = true;
            confirmEmailVerificationButton.disabled = true;
            confirmEmailVerificationButton.textContent = "만료됨";
            emailVerificationCodePanel.hidden = true;
            if (subscriptionReviewDialog.open) subscriptionReviewDialog.close();
            setEmailVerificationState("인증번호가 만료됐어요. 새 인증번호를 받아주세요.", "error");
            updateSubscriptionSubmitState();
            updateVerificationRequestButton();
        };
        if (Date.now() >= expiresAt) expire();
        else expiryTimer = window.setTimeout(expire, expiresAt - Date.now());
    }

    function startVerificationResendCooldown(seconds) {
        verificationResendUntil = Date.now() + (seconds * 1000);
        if (verificationResendTimer) window.clearInterval(verificationResendTimer);
        updateVerificationRequestButton();
        verificationResendTimer = window.setInterval(() => {
            updateVerificationRequestButton();
        }, 1000);
    }

    function setEmailVerificationState(message, state = "error") {
        const verified = state === "verified";
        const invalid = state === "error";
        emailVerificationStatus.textContent = message;
        emailVerificationStatus.className = `meta ${state === "pending" ? "pending" : verified ? "success" : "error"}`;
        emailInput.classList.toggle("has-error", invalid);
        emailInput.classList.toggle("has-success", verified);
        emailInput.setAttribute("aria-invalid", String(invalid));
    }

    function restoreEmailVerificationFromUrl() {
        const token = new URLSearchParams(window.location.search).get("emailVerified");
        if (!token) return;
        emailVerificationToken = token;
        emailVerificationTokenInput.value = token;
        emailVerificationCodePanel.hidden = true;
        setEmailVerificationState("이메일 인증이 끝났어요. 이제 구독을 시작할 수 있어요.", "verified");
        updateSubscriptionSubmitState();
        const cleanUrl = `${window.location.pathname}${window.location.hash || ""}`;
        window.history.replaceState({}, document.title, cleanUrl);
    }

    function normalizeTimeInput(value, fallback) {
        const match = String(value || "").match(/^(\d{2}):(\d{2})/);
        if (!match) return fallback;
        const hour = Number(match[1]);
        const minute = Number(match[2]);
        return hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59
            ? `${match[1]}:${match[2]}` : fallback;
    }

    async function accountFetch(url, options = {}) {
        // A timeout cannot tell us whether the server committed a mutation.
        // Never replay a write automatically.
        const signal = typeof AbortSignal.timeout === "function" ? AbortSignal.timeout(20000) : undefined;
        try {
            return await fetch(url, {cache: "no-store", ...options, signal});
        } catch (error) {
            if (error.name !== "TimeoutError") throw error;
            throw new Error(options.method
                ? "처리 결과를 확인하지 못했어요. 내 구독에서 현재 상태를 확인해주세요."
                : "조회가 지연되고 있어요. 잠시 후 다시 확인해주세요.");
        }
    }

    function getNetworkError(error, fallback) {
        const message = String(error?.message || "").trim();
        return error instanceof TypeError || !message || message === "Failed to fetch"
            ? fallback
            : message;
    }

    function saveSubscriptionDraft() {
        const draft = {
            step: verificationRequestedEmail ? "code" : "details",
            verificationExpiresAt,
            verificationResendUntil,
            savedAt: Date.now(),
            forecastDayOffset,
            version: 2,
            signedIn,
            ageGroup: "NONE",
            gender: "NONE",
            temperatureSensitivity: document.getElementById("temperatureSensitivity").value,
            activityType: document.getElementById("activityType").value,
            selectedLocation,
            morningEnabled: document.getElementById("morningEnabled").checked,
            afternoonEnabled: document.getElementById("afternoonEnabled").checked,
            eveningEnabled: document.getElementById("eveningEnabled").checked,
            morningTime: document.getElementById("morningTime").value,
            afternoonTime: document.getElementById("afternoonTime").value,
            eveningTime: document.getElementById("eveningTime").value,
            smartAlertEnabled: document.getElementById("smartAlertEnabled").checked,
            rainAlertEnabled: document.getElementById("rainAlertEnabled").checked,
            temperatureAlertEnabled: document.getElementById("temperatureAlertEnabled").checked,
            airQualityAlertEnabled: document.getElementById("airQualityAlertEnabled").checked,
            windAlertEnabled: document.getElementById("windAlertEnabled").checked,
            subscriptionSource
        };
        try {
            sessionStorage.setItem(subscriptionDraftKey, JSON.stringify(draft));
        } catch {
            // Restricted storage must not prevent login or email verification.
        }
    }

    function restoreSubscriptionDraft() {
        try {
            const stored = sessionStorage.getItem(subscriptionDraftKey);
            if (!stored) return;
            const draft = JSON.parse(stored);
            if (draft.version !== 2 || (draft.signedIn && !signedIn) || !Number.isFinite(draft.savedAt) || draft.savedAt > Date.now() || Date.now() - draft.savedAt > 30 * 60_000) {
                sessionStorage.removeItem(subscriptionDraftKey);
                return;
            }
            if (!signedIn) return;
            document.getElementById("temperatureSensitivity").value = draft.temperatureSensitivity || "NONE";
            document.getElementById("activityType").value = draft.activityType || "DAILY";
            document.getElementById("morningEnabled").checked = draft.morningEnabled !== false;
            document.getElementById("afternoonEnabled").checked = Boolean(draft.afternoonEnabled);
            document.getElementById("eveningEnabled").checked = Boolean(draft.eveningEnabled);
            document.getElementById("morningTime").value = normalizeTimeInput(draft.morningTime, "06:30");
            document.getElementById("afternoonTime").value = normalizeTimeInput(draft.afternoonTime, "11:30");
            document.getElementById("eveningTime").value = normalizeTimeInput(draft.eveningTime, "18:30");
            document.getElementById("smartAlertEnabled").checked = Boolean(draft.smartAlertEnabled);
            document.getElementById("rainAlertEnabled").checked = draft.rainAlertEnabled !== false;
            document.getElementById("temperatureAlertEnabled").checked = draft.temperatureAlertEnabled !== false;
            document.getElementById("airQualityAlertEnabled").checked = draft.airQualityAlertEnabled !== false;
            document.getElementById("windAlertEnabled").checked = draft.windAlertEnabled !== false;
            subscriptionSource = draft.subscriptionSource === "weather_window" ? "weather_window" : "direct";
            locationQuery.value = draft.selectedLocation?.locationName || "";
            syncLocationSearchControls();
            if (draft.selectedLocation) {
                selectedLocation = WeatherWorkspace.normalizeLocation(draft.selectedLocation);
                if (!selectedLocation) throw new Error("지역 정보가 올바르지 않습니다.");
                if ([1,2].includes(draft.forecastDayOffset)) {
                    forecastDayOffset = draft.forecastDayOffset;
                    previewPeriod = WeatherLetter.defaultPeriod(forecastDayOffset);
                    document.querySelectorAll(".day-tab").forEach(tab => {
                        const active = Number(tab.dataset.dayOffset) === forecastDayOffset;
                        tab.classList.toggle("selected", active);
                        tab.setAttribute("aria-pressed", String(active));
                    });
                }
                locationMeta.textContent = `선택 위치: ${selectedLocation.locationName}`;
                loadWeatherPreview(selectedLocation);
            }
            if (draft.step === "code" && !emailVerificationToken) restorePendingVerification(draft);
            openSubscriptionPanel({focusForm: true, scroll: true});
            if (emailVerificationToken) {
                showSubscriptionResult("이메일 인증이 완료됐어요 · 같은 주소로 구독하기를 눌러주세요.", true);
            } else {
                showSubscriptionResult("입력을 이어서 완료해주세요 · 이메일 인증 후 구독할 수 있어요.", true);
            }
        } catch (error) {
            try { sessionStorage.removeItem(subscriptionDraftKey); } catch { /* Storage may be unavailable. */ }
        }
    }

    async function restorePendingVerification(draft) {
        const version = verificationVersion;
        setEmailVerificationState("이 계정에서 요청한 인증번호를 확인하고 있어요.", "pending");
        try {
            const response = await accountFetch("/api/users/me/verification", {cache: "no-store"});
            const pending = response.status === 204 ? null : await response.json();
            if (version !== verificationVersion || emailVerificationToken) return;
            if (!response.ok) throw new Error();
            const expiry = Date.parse(pending?.expiresAtKst);
            if (!pending?.email || expiry !== draft.verificationExpiresAt || expiry <= Date.now()) {
                setEmailVerificationState("이 계정에 이어서 쓸 수 있는 인증번호가 없어요. 새로 받아주세요.", "pending");
                return;
            }
            emailInput.value = verificationRequestedEmail = pending.email;
            emailVerificationCodePanel.hidden = false;
            setEmailVerificationState(pending.message, "pending");
            markVerificationExpiry(expiry);
            if (draft.verificationResendUntil > Date.now()) {
                startVerificationResendCooldown(Math.min(30, (draft.verificationResendUntil - Date.now()) / 1000));
            } else {
                updateVerificationRequestButton();
            }
            if (document.activeElement === emailInput) emailVerificationCodeInput.focus();
        } catch {
            if (version === verificationVersion) {
                setEmailVerificationState("인증 정보를 불러오지 못했어요. 새로고침하거나 새 번호를 받아주세요.", "error");
            }
        }
    }

    async function searchLocations({suggest = false} = {}) {
        clearTimeout(autocompleteTimer);
        searchResult.className = "result";
        searchResult.textContent = "";
        const query = locationQuery.value.trim();
        if (!query) {
            showResult("동네나 역 이름을 입력해 주세요.", false);
            markInvalid(locationQuery, "searchResult");
            return;
        }
        const searchVersion = ++locationSearchVersion;
        requestControllers.get("coordinates")?.abort();
        currentLocationButton.disabled = false;
        currentLocationButton.textContent = "현재 위치";

        locationResults.innerHTML = "";
        locationMeta.textContent = `“${query}” 지역을 찾고 있어요.`;
        searchButton.disabled = true;
        searchButton.textContent = "검색 중";

        try {
            const locations = await requestJson(
                `/api/locations/search?query=${encodeURIComponent(query)}`,
                {key: "locations", fallbackMessage: "위치 검색에 실패했습니다."}
            );
            if (searchVersion !== locationSearchVersion) return;
            if (locations.length === 0) {
                locationMeta.textContent = "찾는 곳이 없어요. 동네 이름을 조금 더 자세히 입력해 보세요.";
                return;
            }

            renderLocationResults(locations);
            if (locations.some(location => location.partial)) {
                locationMeta.textContent = "일부 검색 결과만 확인했어요. 다른 곳을 찾으려면 다시 검색해주세요.";
            } else if (!suggest && locations.length === 1) {
                selectLocation(locations[0], 0);
            } else {
                const instruction = routePicker ? "이동할 장소를 골라주세요."
                    : compareSearch ? "비교할 지역을 골라주세요." : "날씨를 볼 장소를 골라주세요.";
                locationMeta.textContent = `${locations.length}곳을 찾았어요. ${instruction}`;

            }
        } catch (error) {
            if (error.name === "AbortError" || searchVersion !== locationSearchVersion) return;
            locationMeta.textContent = "검색한 지역은 그대로예요. 잠시 후 다시 시도해 주세요.";
            showResult(getNetworkError(error, "지역을 찾지 못했어요. 연결을 확인하고 다시 시도해 주세요."), false);
        } finally {
            if (searchVersion === locationSearchVersion) {
                searchButton.disabled = false;
                searchButton.textContent = "검색";
            }
        }
    }

    function useCurrentLocation() {
        cancelLocationLookup();
        locationResults.replaceChildren();
        if (!navigator.geolocation) {
            showResult("이 브라우저는 현재 위치 기능을 지원하지 않습니다.", false);
            return;
        }

        const searchVersion = ++locationSearchVersion;
        requestControllers.get("locations")?.abort();
        searchButton.disabled = false;
        searchButton.textContent = "검색";
        currentLocationButton.disabled = true;
        currentLocationButton.textContent = "확인 중";
        navigator.geolocation.getCurrentPosition(async ({coords}) => {
            if (searchVersion !== locationSearchVersion) return;
            try {
                const params = new URLSearchParams({
                    latitude: coords.latitude,
                    longitude: coords.longitude
                });
                const location = await requestJson(
                    `/api/locations/coordinates?${params.toString()}`,
                    {key: "coordinates", fallbackMessage: "현재 위치를 사용할 수 없습니다."}
                );
                if (searchVersion !== locationSearchVersion) return;
                locationQuery.value = "현재 위치";
                syncLocationSearchControls();
                renderLocationResults([location]);
                selectLocation(location, 0);
            } catch (error) {
                if (searchVersion !== locationSearchVersion || error.name === "AbortError") return;
                showResult(getNetworkError(error, "현재 위치를 확인할 수 없어요. 위치 권한을 확인하거나 지역명을 검색해주세요."), false);
            } finally {
                if (searchVersion === locationSearchVersion) {
                    currentLocationButton.disabled = false;
                    currentLocationButton.textContent = "현재 위치";
                }
            }
        }, (error) => {
            if (searchVersion !== locationSearchVersion) return;
            const message = error?.code === 1
                ? "현재 위치 권한이 꺼져 있어요. 허용하거나 지역명을 검색해주세요."
                : error?.code === 3
                    ? "현재 위치 확인 시간이 지났어요. 다시 시도하거나 지역명을 검색해주세요."
                    : "현재 위치를 확인할 수 없어요. 잠시 후 다시 시도하거나 지역명을 검색해주세요.";
            showResult(message, false);
            locationQuery.focus();
            currentLocationButton.disabled = false;
            currentLocationButton.textContent = "현재 위치";
        }, {enableHighAccuracy: false, timeout: 8000, maximumAge: 300000});
    }

    function renderLocationResults(locations) {
        locationResults.innerHTML = "";
        locations.forEach((location, index) => {
            const button = document.createElement("button");
            button.type = "button";
            button.className = "location-option";
            button.setAttribute("aria-pressed", "false");
            const name = document.createElement("strong");
            name.textContent = location.locationName || "선택 위치";
            const context = document.createElement("span");
            const kind = {REGION: "행정구역", ADDRESS: "주소", STATION: "역", GPS: "현재 위치", PLACE: "장소"};
            context.textContent = [kind[location.kind] || "장소",
                location.regionName !== location.locationName ? location.regionName : "",
                location.localFallback ? "기본 목록" : ""].filter(Boolean).join(" · ");
            button.append(name, context);
            button.addEventListener("click", () => selectLocation(location, index));
            locationResults.appendChild(button);
        });
    }

    function showSelectedForecast() {
        heroWeatherLocation.focus({preventScroll: true});
        const bounds = heroWeatherCard.getBoundingClientRect();
        if (bounds.top < 0 || bounds.top > Math.min(120, window.innerHeight / 4)) {
            heroWeatherCard.scrollIntoView({block: "start", behavior: "instant"});
        }
    }

    function clearSharedLocation() {
        const url = new URL(window.location.href);
        if (url.hash.startsWith("#forecast?")) {
            url.hash = "";
            window.history.replaceState(window.history.state, "", url);
        }
        if (url.searchParams.get("source") !== "share") return;
        for (const param of ["source","location","nx","ny","lat","lng","date","day","period"]) {
            url.searchParams.delete(param);
        }
        window.history.replaceState(window.history.state, "", url);
    }

    function selectLocation(location, index, restore = false) {
        if (routePicker && !restore) {
            // Saved places and coordinates need confirmation against a fresh address search.
            if (!location?.choiceId || location.kind === "GPS") {
                const query = location?.kind === "GPS" ? location.regionName : location?.locationName;
                if (!query || query === "현재 위치") {
                    showResult("행정구역을 확인하지 못했어요. 주소나 역 이름으로 검색해주세요.", false);
                    return;
                }
                locationQuery.value = query;
                syncLocationSearchControls();
                searchLocations({suggest:true});
                return;
            }
            const normalized = WeatherWorkspace.normalizeLocation(location);
            if (!normalized) {
                showResult("이 위치의 예보 격자를 확인하지 못했어요. 다른 장소를 선택해주세요.", false);
                return;
            }
            routeChoices.set(routePicker, {query:locationQuery.value.trim(), id:location.choiceId});
            routePicker.value = normalized.locationName;
            delete routePicker.dataset.suggested;
            document.getElementById(routePicker.id + "Info").textContent = "선택 · " + normalized.regionName;
            invalidateRoute();
            locationSearchDialog.close();
            return;
        }
        location = WeatherWorkspace.normalizeLocation(location);
        if (!location) {
            showResult("지역 정보를 확인할 수 없어요. 지역을 다시 검색해주세요.", false);
            return;
        }
        locationSearchVersion += 1;
        requestControllers.get("coordinates")?.abort();
        currentLocationButton.disabled = false;
        currentLocationButton.textContent = "현재 위치";
        searchButton.disabled = false;
        searchButton.textContent = "검색";
        clearTimeout(autocompleteTimer);
        if (compareSearch) {
            addedComparisonPlace = location;
            rememberLocation(location);
            locationSearchDialog.close();
            return;
        }
        if (!restore) clearSharedLocation();
        selectedLocation = location;
        [...locationResults.children].forEach((element, elementIndex) => {
            element.classList.toggle("selected", elementIndex === index);
            element.setAttribute("aria-pressed", String(elementIndex === index));
        });
        locationMeta.textContent = `선택 위치: ${location.locationName}`;
        showResult(`${location.locationName} 날씨를 불러옵니다.`, true);
        rememberLocation(location);
        writeLocalValue(lastLocationKey, JSON.stringify(location));
        updateFavoriteButton();
        loadWeatherPreview(location);
        const next = afterLocation;
        afterLocation = null;
        if (!restore) window.requestAnimationFrame(() => {
            if (selectedLocation !== location || document.querySelector("dialog[open]")) return;
            showSelectedForecast();
            if (next) next();
        });
    }

    function readLocations(key, limit = 5) {
        try {
            const stored = JSON.parse(readLocalValue(key, "[]"));
            return WeatherWorkspace.uniqueLocations(stored, limit);
        } catch (error) {
            return [];
        }
    }

    function writeLocations(key, locations, limit = 5) {
        return writeLocalValue(key, JSON.stringify(WeatherWorkspace.uniqueLocations(locations, limit)));
    }

    function readLocalValue(key, fallback = "") {
        try { return localStorage.getItem(key) || fallback; } catch { return fallback; }
    }

    function writeLocalValue(key, value) {
        try { localStorage.setItem(key, value); return true; } catch { return false; }
    }

    function migrateLegacyLocations() {
        if (readLocalValue(recentLocationsKey)) return;
        const legacy = readLocalValue(legacyLocationsKey);
        if (legacy) writeLocalValue(recentLocationsKey, legacy);
    }

    function readFavoriteLocations() {
        return readLocations(recentLocationsKey);
    }

    function readSavedLocations() {
        return readLocations(savedLocationsKey, 8);
    }

    function rememberLocation(location) {
        const locations = readFavoriteLocations()
            .filter((item) => WeatherWorkspace.locationKey(item) !== WeatherWorkspace.locationKey(location));
        locations.unshift(location);
        writeLocations(recentLocationsKey, locations);
        renderFavoriteLocations();
    }

    function isSavedLocation(location) {
        return Boolean(location) && readSavedLocations()
            .some((item) => WeatherWorkspace.locationKey(item) === WeatherWorkspace.locationKey(location));
    }

    function updateFavoriteButton() {
        const saved = isSavedLocation(selectedLocation);
        favoriteLocationButton.textContent = saved ? "★ 저장됨" : "☆ 저장";
        favoriteLocationButton.setAttribute("aria-pressed", String(saved));
        favoriteLocationButton.classList.toggle("active", saved);
    }

    function toggleSavedLocation() {
        if (!selectedLocation) {
            showResult("먼저 날씨를 확인할 위치를 선택해주세요.", false);
            return;
        }
        const locations = readSavedLocations();
        const index = locations.findIndex((item) => WeatherWorkspace.locationKey(item) === WeatherWorkspace.locationKey(selectedLocation));
        if (index >= 0) {
            locations.splice(index, 1);
        } else {
            locations.unshift(selectedLocation);
        }
        const stored = writeLocations(savedLocationsKey, locations, 8);
        showResult(stored ? (index >= 0 ? "관심지역에서 삭제했어요." : "관심지역에 저장했어요. 이 기기에서 다시 볼 수 있어요.")
            : "이 브라우저에서는 장소를 저장할 수 없어요. 저장 공간과 사이트 설정을 확인해주세요.", stored);
        updateFavoriteButton();
        renderFavoriteLocations();
    }

    function removeSavedLocation(location) {
        const stored = writeLocations(savedLocationsKey,
            readSavedLocations().filter((item) => WeatherWorkspace.locationKey(item) !== WeatherWorkspace.locationKey(location)), 8);
        if (!stored) showResult("저장한 장소를 삭제하지 못했어요. 브라우저 저장 공간을 확인해주세요.", false);
        updateFavoriteButton();
        renderFavoriteLocations();
        if (locationSearchDialog.open) locationQuery.focus();
    }

    function selectStoredLocation(location, restore = false) {
        locationQuery.value = location.locationName;
        syncLocationSearchControls();
        locationResults.innerHTML = "";
        selectLocation(location, -1, restore);
    }

    function removeRecentLocation(location) {
        const key = WeatherWorkspace.locationKey(location);
        const remaining = readFavoriteLocations().filter(item => WeatherWorkspace.locationKey(item) !== key);
        if (!writeLocations(recentLocationsKey, remaining)) {
            showResult("기록을 지우지 못했어요. 브라우저 저장 권한을 확인해주세요.", false);
            return;
        }
        try {
            const last = JSON.parse(readLocalValue(lastLocationKey, "null"));
            if (WeatherWorkspace.locationKey(last) === key) localStorage.removeItem(lastLocationKey);
            localStorage.removeItem(legacyLocationsKey);
            const snapshots = JSON.parse(readLocalValue(snapshotKey, "{}"));
            for (const [id, record] of Object.entries(snapshots)) {
                if (WeatherWorkspace.locationKey(record.location) === key) delete snapshots[id];
            }
            writeLocalValue(snapshotKey, JSON.stringify(snapshots));
        } catch { /* malformed local state is ignored on restore */ }
        renderFavoriteLocations();
        locationQuery.focus({preventScroll: true});
    }

    function localPlaceName(place) {
        return WeatherWorkspace.displayName(place, [place, ...readSavedLocations(), ...readFavoriteLocations()]);
    }

    function renderFavoriteLocations() {
        renderPlaceShortcuts();
        favoriteLocations.innerHTML = "";
        const saved = readSavedLocations();
        const recent = readFavoriteLocations();
        if (saved.length > 0) {
            const title = document.createElement("span");
            title.className = "location-group-title";
            title.textContent = "저장한 장소";
            favoriteLocations.appendChild(title);
            const savedRow = document.createElement("div");
            savedRow.className = "favorite-locations";
            saved.forEach((location) => {
                const wrapper = document.createElement("div");
                wrapper.className = "saved-location";
                const button = document.createElement("button");
                button.type = "button";
                button.className = "favorite-location";
                button.textContent = `★ ${localPlaceName(location)}`;
                button.addEventListener("click", () => selectStoredLocation(location));
                const remove = document.createElement("button");
                remove.type = "button";
                remove.className = "saved-location-remove";
                remove.title = `${localPlaceName(location)} 저장 해제`;
                remove.setAttribute("aria-label", `${localPlaceName(location)} 저장 해제`);
                remove.textContent = "×";
                remove.addEventListener("click", () => removeSavedLocation(location));
                wrapper.append(button, remove);
                savedRow.appendChild(wrapper);
            });
            favoriteLocations.appendChild(savedRow);
        }
        if (recent.some(location => !isSavedLocation(location))) {
            const title = document.createElement("span");
            title.className = "location-group-title";
            title.textContent = "최근 검색";
            favoriteLocations.appendChild(title);
        }
        recent.filter(location => !isSavedLocation(location)).forEach((location) => {
            const button = document.createElement("button");
            button.type = "button";
            button.className = "favorite-location";
            button.textContent = localPlaceName(location);
            button.addEventListener("click", () => selectStoredLocation(location));
            const wrapper = document.createElement("div");
            wrapper.className = "saved-location";
            const remove = document.createElement("button");
            remove.type = "button";
            remove.className = "saved-location-remove";
            remove.setAttribute("aria-label", localPlaceName(location) + " 최근 기록 삭제");
            remove.textContent = "×";
            remove.addEventListener("click", () => removeRecentLocation(location));
            wrapper.append(button, remove);
            favoriteLocations.appendChild(wrapper);
        });
        if (saved.length === 0 && recent.length === 0) {
            const empty = document.createElement("span");
            empty.className = "location-empty";
            empty.textContent = "선택한 지역은 이 기기에 저장돼요.";
            favoriteLocations.appendChild(empty);
        }
    }

    function showResult(message, ok) {
        searchResult.textContent = message;
        searchResult.className = ok ? "result ok" : "result error";
        const status = document.getElementById("weatherActionStatus");
        status.textContent = message;
        status.hidden = !selectedLocation || locationSearchDialog.open;
        status.dataset.state = ok ? "success" : "error";
    }

    function renderPlaceShortcuts() {
        const container = document.getElementById("placeShortcuts");
        container.replaceChildren();
        const places = WeatherWorkspace.uniqueLocations([selectedLocation, ...readSavedLocations(), ...readFavoriteLocations()], 4);
        container.hidden = !selectedLocation;
        const mobile = document.createElement("details");
        mobile.className = "place-switcher";
        const summary = document.createElement("summary");
        summary.textContent = "지역 변경";
        const menu = document.createElement("div");
        menu.className = "place-switch-menu";
        const searchAction = document.createElement("button");
        searchAction.type = "button";
        searchAction.className = "place-search-action";
        searchAction.textContent = "다른 지역 검색";
        searchAction.addEventListener("click", () => {
            mobile.open = false;
            locationSearchInvoker = summary;
            openLocationSearch();
        });
        menu.appendChild(searchAction);
        mobile.append(summary, menu);
        mobile.addEventListener("keydown", event => {
            if (event.key === "Escape" && mobile.open) { mobile.open = false; summary.focus(); event.stopPropagation(); }
        });
        places.forEach(location => {
                const button = document.createElement("button");
                button.type = "button";
                button.textContent = localPlaceName(location);
                button.setAttribute("aria-pressed", String(WeatherWorkspace.locationKey(location) === WeatherWorkspace.locationKey(selectedLocation)));
                button.addEventListener("click", () => { mobile.open = false; selectStoredLocation(location); });
                menu.appendChild(button);
        });
        container.appendChild(mobile);
        const compare = document.createElement("button");
        compare.type = "button";
        compare.className = "place-compare-action";
        compare.id = "compareWeather";
        compare.textContent = "지역 비교";
        compare.setAttribute("aria-label", "지역 비교 · 같은 시각의 날씨");
        compare.addEventListener("click", () => locationComparison.open());
        container.appendChild(compare);
    }

    function restoreLastLocation() {
        if (selectedLocation) return;
        try {
            const location = WeatherWorkspace.normalizeLocation(JSON.parse(readLocalValue(lastLocationKey, "null")));
            if (location) selectStoredLocation(location, true);
        } catch { /* A damaged preference is not a page error. */ }
    }

    function showSubscriptionResult(message, ok) {
        subscriptionResult.textContent = message;
        subscriptionResult.className = ok
            ? "result subscription-result ok"
            : "result subscription-result error";
    }

    function openSubscriptionPanel(options = {}) {
        const {focusForm = true, scroll = true} = options;
        if (!subscribeDrawer) return;
        if (!selectedLocation) {
            afterLocation = openSubscriptionPanel;
            openLocationSearch();
            locationMeta.textContent = "메일로 받을 지역을 먼저 선택해주세요.";
            return;
        }
        if (subscriptionRecord?.subscribed || subscriptionRecord?.paused) {
            const manager = document.querySelector(".manager-drawer");
            manager.open = true;
            manager.scrollIntoView({block: "start"});
            manager.querySelector("summary").focus({preventScroll:true});
            return;
        }
        document.getElementById("subscriptionPlace").textContent = "수신 지역 · " + locationContext(selectedLocation);
        if (!signedIn) {
            document.getElementById("subscriptionIntroTitle").textContent = selectedLocation.locationName + " 날씨 메일";
            const schedule = document.getElementById("introSchedule");
            schedule.hidden = subscriptionSource !== "weather_window";
            if (!schedule.hidden) schedule.textContent = document.getElementById("scheduleSummary").textContent +
                " · 매일 반복, 가입 전 발송일을 확인할 수 있어요.";
            if (document.activeElement === document.body) document.getElementById("startMail").focus({preventScroll: true});
            subscriptionIntro.showModal();
            return;
        }
        subscribeDrawer.open = true;
        const target = !emailVerificationCodePanel.hidden && !emailVerificationCodeInput.disabled
            ? emailVerificationCodeInput : emailVerificationToken ? document.getElementById("name") : emailInput;
        const scrollTarget = subscribeDrawer;
        if (scroll) {
            const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
            scrollTarget?.scrollIntoView({behavior: reduceMotion ? "auto" : "smooth", block: "center"});
        }
        if (focusForm) {
            const focusDelay = scroll && !window.matchMedia("(prefers-reduced-motion: reduce)").matches ? 350 : 0;
            window.setTimeout(() => {
                if (!subscribeDrawer.open || document.querySelector("dialog[open]")) return;
                const active = document.activeElement;
                if (signupForm.contains(active) && active !== target) return;
                const focus = target === emailInput && !emailVerificationCodePanel.hidden
                    && !emailVerificationCodeInput.disabled ? emailVerificationCodeInput : target;
                focus?.focus();
            }, focusDelay);
        }
    }

    function locationContext(location) {
        return WeatherWorkspace.locationContext(location);
    }

    function jumpToHour(hour, openDetail = true) {
        const index = hourlyForecastHours.findIndex(point => point.time === hour.time);
        if (index < 0) return;
        if (!hourlyForecastExpanded && index >= initialHourlyForecastCount) {
            hourlyForecastExpanded = true;
            renderHourlyForecastItems();
        }
        const button = hourlyTrack.querySelectorAll("button.hourly-item")[index];
        button?.scrollIntoView({inline: "center", block: "center"});
        button?.focus({preventScroll: true});
        if (openDetail) showHourlyDetail(hour);
    }

    const recovery = document.getElementById("forecastRecovery");
    const retryForecast = document.getElementById("retryForecast");
    const recoveryMessage = document.getElementById("recoveryMessage");
    function updateRecovery() {
        // An individual source can fail independently. Collapse only a complete
        // outage, after every applicable request has settled and no snapshot exists.
        if (dailyLoading || hoursLoading || heroWeatherStatus.getAttribute("aria-busy") === "true") return;
        const missingDay = !dailyForecast && !document.getElementById("dailyError").hidden;
        const outage = missingDay && !currentObservation && !hourlyForecastHours.length && !hourlyError.hidden;
        mainContent.classList.toggle("missing-daily", missingDay);
        mainContent.classList.toggle("missing-forecast", outage);
        document.getElementById("styleHint").textContent = missingDay
            ? "일별 예보를 다시 확인하면 옷차림을 볼 수 있어요." : "위에서 시간대를 선택하면 바뀌어요.";
        recovery.hidden = !outage;
        if (outage) {
            recoveryMessage.textContent = localDateValue(forecastDayOffset) + (forecastDayOffset === 0
                ? " 관측과 예보를 확인할 수 없어요. 선택한 지역은 그대로예요."
                : " 예보를 확인할 수 없어요. 선택한 지역과 날짜는 그대로예요.");
        }
    }

    retryForecast.addEventListener("click", async () => {
        if (!selectedLocation || retryForecast.disabled) return;
        const version = weatherLoadVersion;
        const location = selectedLocation;
        const focused = document.activeElement === retryForecast;
        retryForecast.disabled = true;
        retryForecast.textContent = "확인 중";
        recoveryMessage.textContent = "선택한 지역의 자료를 다시 확인하고 있어요.";
        const work = [loadHourlyForecast(location, {forceRefresh:true, loadVersion:version}),
            loadDailyForecast(location, {forceRefresh:true}, version)];
        if (!forecastDayOffset) work.push(loadCurrentWeather(location, {forceRefresh:true}, version));
        if (latestWarnings?.status === "UNAVAILABLE") work.push(loadWarnings(location, version, true, false));
        try {
            await Promise.allSettled(work);
        } finally {
            retryForecast.disabled = false;
            retryForecast.textContent = "다시 확인";
            if (version === weatherLoadVersion) {
                updateRecovery();
                if (focused && [retryForecast,document.body].includes(document.activeElement)) {
                    if (recovery.hidden) {
                        heroWeatherCard.tabIndex = -1;
                        heroWeatherCard.focus({preventScroll:true});
                    } else retryForecast.focus({preventScroll:true});
                }
            }
        }
    });

    function updateOverview() {
        updateRecovery();
        WeatherOverview.renderNeeds({
            daily: dailyForecast, hours: hourlyForecastHours, startHour: firstExpectedHour(), current: currentObservation,
            date: localDateValue(forecastDayOffset), dayOffset: forecastDayOffset,
            warnings: latestWarnings, stored: usingSnapshot || dailyForecast?.morning?.fallbackData,
            hourlyFallback: hourlyProvenance?.fallback, selected: dailyForecast?.[previewPeriod.toLowerCase()], format: formatTemperature,
            formatTime: formatIssuedAt, loading: dailyLoading || hoursLoading, onJump: jumpToHour
        });
        renderGoOutWindow();
    }

    async function loadWarnings(location, version, forceRefresh = false, reconcile = true, background = false) {
        const sequence = loadWarnings.sequence = (loadWarnings.sequence || 0) + 1;
        const previous = latestWarnings;
        const checkedAt = Date.now();
        warningBanner.hidden = false;
        warningBanner.setAttribute("aria-busy", "true");
        if (!background) {
            warningBanner.dataset.status = "loading";
            warningBanner.textContent = "기상청 특보 확인 중";
        }
        renderGoOutWindow();
        let response;
        try {
            const query = new URLSearchParams({locationName: locationContext(location)});
            response = await requestJson("/api/weather/warnings?" + query, {key: "warnings", forceRefresh});
        } catch (error) {
            if (error.name === "AbortError") return;
        }
        if (sequence !== loadWarnings.sequence || version !== weatherLoadVersion || location !== selectedLocation) return;
        lastForecastRequest.warningsAt = checkedAt;
        latestWarnings = response || {status: "UNAVAILABLE"};
        const changed = WeatherLetter.warningIdentity(previous) !== WeatherLetter.warningIdentity(latestWarnings);
        const expanded = warningBanner.querySelector("details")?.open;
        const control = warningBanner.contains(document.activeElement) ? document.activeElement.tagName.toLowerCase() : "";
        WeatherOverview.renderWarnings(latestWarnings, formatIssuedAt, () => loadWarnings(location, version, true), forecastDayOffset);
        warningBanner.setAttribute("aria-busy", "false");
        if (expanded && warningBanner.querySelector("details")) warningBanner.querySelector("details").open = true;
        if (control) (warningBanner.querySelector(control) || warningBanner.querySelector("a"))?.focus({preventScroll:true});
        if (reconcile && changed) {
            invalidateDecision();
            loadWeatherPlanner.sequence = (loadWeatherPlanner.sequence || 0) + 1;
            requestControllers.get("planner")?.abort();
            weatherPlannerData = null;
            weatherPlanner.hidden = true;
            weatherPlanner.setAttribute("aria-busy", "false");
            addPlannerCalendar.disabled = true;
            mailPreviewData = null;
        }
        const refreshAir = checkedAt - (lastForecastRequest.dailyAt ?? lastForecastRequest.at) >= 600_000;
        if (reconcile && forceRefresh && dailyForecast && (refreshAir || (changed && response?.status !== "UNAVAILABLE"))) {
            lastForecastRequest.dailyAt = checkedAt;
            loadDailyForecast(location, {forceRefresh: true}, version);
        }
        updateOverview();
    }

    function retrySource(id, target, request) {
        const button = document.getElementById(id);
        button.addEventListener("click", async () => {
            const version = weatherLoadVersion;
            const focused = document.activeElement === button;
            button.disabled = true;
            const label = button.textContent;
            button.textContent = "확인 중";
            try {
                await request(selectedLocation, {forceRefresh:true, loadVersion:version}, version);
            } finally {
                button.disabled = false;
                button.textContent = label;
                if (focused && version === weatherLoadVersion && [button, document.body].includes(document.activeElement)) {
                    const result = button.hidden ? document.getElementById(target) : button;
                    if (result !== button) result.tabIndex = -1;
                    result.focus({preventScroll:true});
                    result.scrollIntoView({block:"nearest"});
                }
            }
        });
    }
    retrySource("retryDaily", "heroWeatherLocation", loadDailyForecast);
    retrySource("retryAir", "airOverviewHeading", loadDailyForecast);
    retrySource("retryCurrent", "heroWeatherTemperature", loadCurrentWeather);
    retrySource("retryHourly", "hourlyWeather", loadHourlyForecast);

    async function loadWeatherPreview(location, options = {}) {
        lastForecastRequest = {at: Date.now(), startHour: firstExpectedHour()};
        mainContent.classList.add("has-weather-location");
        mainContent.classList.remove("missing-forecast", "missing-daily");
        recovery.hidden = true;
        document.getElementById("styleHint").textContent = "위에서 시간대를 선택하면 바뀌어요.";
        document.getElementById("scorePeriod").textContent = "외출 참고 점수";
        locationSearchDialog.removeAttribute("data-inline");
        if (locationSearchDialog.open) locationSearchDialog.close("selected");
        const loadVersion = ++weatherLoadVersion;
        document.getElementById("weatherActionStatus").hidden = true;
        document.getElementById("dailyError").hidden = true;
        document.getElementById("currentError").hidden = true;
        const dayOffset = forecastDayOffset;
        heroWeatherStatus.setAttribute("aria-busy", "false");
        document.getElementById("currentPending").hidden = true;
        latestWarnings = null;
        mailPreviewData = null;
        usingSnapshot = false;
        hourlyProvenance = null;
        dailyLoading = hoursLoading = true;
        document.getElementById("subscriptionPlace").textContent = "수신 지역 · " + locationContext(location);
        document.getElementById("mailRegionTitle").textContent = localPlaceName(location) + " 날씨 메일";
        for (const id of ["retryCurrent","retryHourly","retryDaily","retryAir"]) document.getElementById(id).hidden = true;
        ["daily", "current", "hourly", "planner", "decision", "warnings", "mail-preview"].forEach((key) => requestControllers.get(key)?.abort());
        weatherPlannerData = null;
        weatherPlanner.hidden = true;
        weatherPlanner.setAttribute("aria-busy", "false");
        plannerDays.replaceChildren();
        addPlannerCalendar.disabled = true;
        decisionWindow.hidden = !advancedWeatherTools.open;
        addDecisionCalendar.disabled = true;
        weatherDecisionData = null;
        decisionWindow.setAttribute("aria-busy", "false");
        loadDecisionWindowButton.disabled = false;
        loadDecisionWindowButton.textContent = "최적 시간 찾기";
        decisionResult.hidden = true;
        decisionError.hidden = true;
        weatherPreview.hidden = false;
        weatherPreview.setAttribute("aria-busy", "true");
        weatherPreview.className = "weather-preview is-loading";
        hideSnapshotNote();
        refreshWeatherButton.disabled = true;
        refreshWeatherButton.textContent = "↻ 확인 중";
        weatherPreviewTitle.textContent = `${location.locationName} 날씨 미리보기`;
        weatherPreviewMain.textContent = "날씨를 불러오는 중";
        const letterHeadline = document.getElementById("weatherLetterHeadline");
        if (letterHeadline) letterHeadline.textContent = "예보를 확인하고 있어요";
        ["weatherLetterRange", "weatherLetterRain", "weatherLetterAir"].forEach((id) => {
            const value = document.getElementById(id);
            if (value) value.textContent = "확인 중";
        });
        heroWeatherCard.dataset.state = "loading";
        heroWeatherCard.hidden = false;
        heroWeatherLocation.textContent = localPlaceName(location) || "선택한 위치";
        heroWeatherStatus.textContent = forecastDayOffset === 0 ? "오늘 날씨" : `${forecastDayOffset === 1 ? "내일" : "모레"} 예보`;
        heroWeatherTemperature.textContent = "···";
        heroWeatherCondition.textContent = "날씨를 불러오는 중이에요";
        heroWeatherFeelsLike.textContent = "기상청 관측과 예보를 확인합니다.";
        heroWeatherPrecipitation.textContent = "강수 확인 중";
        heroWeatherWind.textContent = "바람 확인 중";
        document.getElementById("heroWeatherHumidity").textContent = "습도 확인 중";
        document.getElementById("airReadings").replaceChildren();
        heroWeatherObservedAt.textContent = forecastDayOffset ? "예보 발표 시각 확인 중" : "관측 시각 확인 중";
        setWeatherIcon(heroWeatherIcon, "unknown");
        heroWeatherAction.href = "#hourlyWeather";
        heroWeatherActionLabel.textContent = "시간별 예보 보기";
        weatherDetail.textContent = "선택한 위치의 날씨를 분석하고 있어요.";
        outingScore.textContent = "-점";
        outingScoreLabel.textContent = "-";
        weatherDecisionHeadline.textContent = "외출 참고 정보를 불러오는 중입니다.";
        weatherDecisionDetail.textContent = "기상 자료와 정해진 기준으로 계산한 참고 정보입니다.";
        personalizationSummary.textContent = "활동 목적과 체감 성향을 반영하고 있어요.";
        decisionExplanation.textContent = "선택한 위치의 위험 요인을 분석합니다.";
        riskFactorList.replaceChildren();
        document.getElementById("airOverviewHeading").textContent = "지역 공기질";
        weatherAir.hidden = true;
        weatherAir.textContent = "정보 확인 중";
        weatherAirStation.textContent = "에어코리아";
        warningBanner.hidden = true;
        warningBanner.textContent = "";
        uvDisplay.textContent = "확인 중";
        uvAdvice.textContent = "외출 시간을 분석하고 있어요.";
        pollenDisplay.textContent = "확인 중";
        pollenAdvice.textContent = "알레르기 위험을 분석하고 있어요.";
        safetySummary.textContent = "확인 중";
        styleHeadline.textContent = "스타일 추천을 준비 중입니다.";
        styleSummary.textContent = "날씨와 취향 정보를 조합하고 있어요.";
        styleTop.textContent = "-";
        styleBottom.textContent = "-";
        styleFootwear.textContent = "-";
        styleOuter.textContent = "-";
        styleColor.textContent = "-";
        styleCaution.textContent = "-";
        actionUmbrella.textContent = "확인 중";
        actionMask.textContent = "확인 중";
        actionOutdoor.textContent = "확인 중";
        dailyInsight.hidden = true;
        goOutWindow.hidden = true;
        goOutWindowData = null;
        goOutWindowTrack.replaceChildren();
        dailyPeriods.hidden = true;
        dailyPeriodsHeadingWrap.hidden = true;
        hourlyWeather.hidden = false;
        delete hourlyWeather.dataset.forecastDate;
        hourlyHeadline.textContent = "시간별 기온과 강수 흐름을 불러오고 있어요.";
        hourlyRainSummary.textContent = "강수 확인 중";
        hourlyTrack.innerHTML = "";
        document.getElementById("hourlyLegend").hidden = true;
        hourlyForecastHours = [];
        hourlyForecastExpanded = false;
        toggleHourlyForecastButton.hidden = true;
        toggleHourlyForecastButton.setAttribute("aria-expanded", "false");
        hourlySource.textContent = "기상청 발표 시각 확인 중";
        hourlyError.hidden = true;
        dailyForecast = null;
        currentObservation = null;
        document.getElementById("airObservationContext").textContent = "선택한 지역의 측정소를 확인하고 있어요.";
        document.getElementById("dataFreshness").textContent = "원천자료 확인 중";

        updateOverview();
        updateScheduleNote();
        if (!routeOrigin.value || routeOrigin.value === routeOrigin.dataset.suggested) {
            if (routeOrigin.value !== location.locationName) invalidateRoute();
            routeOrigin.value = location.locationName === "현재 위치" ? location.regionName : location.locationName;
            routeOrigin.dataset.suggested = routeOrigin.value;
        }
        loadWarnings(location, loadVersion, Boolean(options.forceRefresh), false);
        if (dayOffset === 0) {
            loadCurrentWeather(location, options, loadVersion);
        }
        // Hourly data is useful even when the combined daily briefing fails.
        loadHourlyForecast(location, {...options, loadVersion});
        return loadDailyForecast(location, options, loadVersion);
    }

    async function loadDailyForecast(location, options, loadVersion) {
        const dayOffset = forecastDayOffset;
        const requestVersion = loadDailyForecast.sequence = (loadDailyForecast.sequence || 0) + 1;
        const isCurrentLoad = () => requestVersion === loadDailyForecast.sequence && loadVersion === weatherLoadVersion
            && selectedLocation === location && forecastDayOffset === dayOffset;
        document.getElementById("retryDaily").hidden = true;
        weatherPreview.setAttribute("aria-busy", "true");
        dailyLoading = true;

        try {
            const params = new URLSearchParams({
                nx: location.nx,
                ny: location.ny,
                locationName: locationContext(location),
                ageGroup: "NONE",
                gender: "NONE",
                temperatureSensitivity: document.getElementById("temperatureSensitivity").value,
                activityType: document.getElementById("activityType").value,
                dayOffset
            });
            if (options.forceRefresh) params.set("refresh", Date.now().toString());
            const forecast = await requestJson(`/api/weather/daily?${params.toString()}`, {
                key: "daily",
                forceRefresh: Boolean(options.forceRefresh),
                fallbackMessage: "날씨를 불러오지 못했습니다."
            });
            if (!isCurrentLoad()) return;
            if (forecast.forecastDate && WeatherWorkspace.normalizeDate(forecast.forecastDate) !== localDateValue(dayOffset)) {
                throw new Error("선택일과 예보 날짜가 달라요. 다시 확인해주세요.");
            }
            usingSnapshot = false;
            hideSnapshotNote();
            dailyForecast = forecast;
            document.getElementById("dailyError").hidden = true;
            document.getElementById("retryDaily").hidden = !forecast.morning?.fallbackData;
            if (!forecast[previewPeriod.toLowerCase()]?.time || forecast[previewPeriod.toLowerCase()]?.tmp === "-") {
                previewPeriod = ["MORNING","AFTERNOON","EVENING"].find(key => WeatherLetter.number(forecast[key.toLowerCase()]?.tmp) !== null) || previewPeriod;
            }
            saveWeatherSnapshot(location, dayOffset, dailyForecast);
            updateDataFreshness(
                dailyForecast.morning?.dataFetchedAt,
                Boolean(dailyForecast.morning?.fallbackData)
            );
            renderDailyInsight();
            renderSelectedPeriod(location);
            if (advancedWeatherTools?.open && !weatherPlannerData
                && weatherPlanner.getAttribute("aria-busy") !== "true") {
                loadWeatherPlanner(location, {...options, loadVersion});
            }
        } catch (error) {
            if (error.name === "AbortError" || !isCurrentLoad()) return;
            document.getElementById("retryDaily").hidden = false;
            const cached = readWeatherSnapshot(location, dayOffset);
            if (cached?.forecast) {
                dailyForecast = cached.forecast;
                document.getElementById("dailyError").hidden = true;
                usingSnapshot = true;
                updateDataFreshness(dailyForecast.morning?.dataFetchedAt, true);
                renderDailyInsight();
                renderSelectedPeriod(location);
                showSnapshotNote(`최신 원천자료를 불러오지 못해 ${formatIssuedAt(cached.savedAt)}에 저장한 예보를 보여드려요.`);
                weatherPreviewMain.textContent = "저장된 예보로 확인 중";
                weatherDetail.textContent = "네트워크가 회복되면 새로고침 버튼으로 최신 예보를 다시 확인할 수 있어요.";
            } else {
                dailyForecast = null;
                usingSnapshot = false;
                dailyInsight.hidden = true;
                dailyPeriods.hidden = true;
                dailyPeriodsHeadingWrap.hidden = true;
                goOutWindow.hidden = true;
                document.getElementById("retryAir").hidden = true;
                document.getElementById("scorePeriod").textContent = "외출 점수 미제공";
                styleHeadline.textContent = "옷차림을 판단할 예보가 부족해요.";
                styleSummary.textContent = "";
                weatherDecisionHeadline.textContent = "외출 판단을 보류해요.";
                weatherDecisionDetail.textContent = "";
                uvDisplay.textContent = pollenDisplay.textContent = safetySummary.textContent = "자료 미확인";
                uvAdvice.textContent = pollenAdvice.textContent = "";
                weatherPreviewMain.textContent = "일별 예보를 불러오지 못했어요";
                const message = getNetworkError(error, "날씨 정보를 불러오지 못했어요. 잠시 후 다시 시도해주세요.");
                weatherDetail.textContent = message;
                weatherAir.hidden = false;
                weatherAir.textContent = "측정 자료 없음";
                weatherAirStation.textContent = "에어코리아";
                document.getElementById("airObservationContext").textContent = "측정소와 관측 시각 미확인";
                document.getElementById("airReadings").replaceChildren();
                if (!currentObservation) updateDataFreshness(null);
                if (!currentObservation) {
                    heroWeatherCard.dataset.state = "error";
                    heroWeatherTemperature.textContent = "--°";
                    heroWeatherCondition.textContent = "날씨를 불러오지 못했어요";
                    heroWeatherFeelsLike.textContent = "관측 또는 예보를 다시 확인해 주세요.";
                    heroWeatherWind.textContent = "바람 미확인";
                    heroWeatherPrecipitation.textContent = "강수 미확인";
                    document.getElementById("heroWeatherHumidity").textContent = "습도 미확인";
                    if (forecastDayOffset) heroWeatherObservedAt.textContent = "예보 발표 시각 미확인";
                }
                const errorNote = document.getElementById("dailyError");
                errorNote.textContent = message;
                errorNote.hidden = false;
            }
            renderWeatherLetter();
        } finally {
            if (isCurrentLoad()) {
                dailyLoading = false;
                updateOverview();
                weatherPreview.setAttribute("aria-busy", "false");
                weatherPreview.classList.remove("is-loading");
                refreshWeatherButton.disabled = false;
                refreshWeatherButton.textContent = "↻ 새로고침";
                updateFavoriteButton();
                const status = document.getElementById("weatherActionStatus");
                if (status.textContent.endsWith("날씨를 불러옵니다.")) status.hidden = true;
            }
        }
    }

    async function loadCurrentWeather(location, options = {}, loadVersion = weatherLoadVersion) {
        const requestVersion = loadCurrentWeather.sequence = (loadCurrentWeather.sequence || 0) + 1;
        const isCurrentLoad = () => requestVersion === loadCurrentWeather.sequence && loadVersion === weatherLoadVersion
            && selectedLocation === location && forecastDayOffset === 0;
        if (!isCurrentLoad()) return;
        document.getElementById("retryCurrent").hidden = true;
        document.getElementById("currentError").hidden = true;
        heroWeatherStatus.setAttribute("aria-busy", "true");
        const pending = document.getElementById("currentPending");
        pending.hidden = !currentObservation && !dailyForecast;
        if (pending.hidden) heroWeatherObservedAt.textContent = "현재 관측 확인 중";
        try {
            const params = new URLSearchParams({
                nx: location.nx,
                ny: location.ny,
                locationName: locationContext(location)
            });
            if (options.forceRefresh) params.set("refresh", Date.now().toString());
            const observation = await requestJson(`/api/weather/current?${params.toString()}`, {
                key: "current",
                forceRefresh: Boolean(options.forceRefresh),
                fallbackMessage: "현재 관측을 불러오지 못했습니다."
            });
            if (!isCurrentLoad()) return;
            const age = Date.now() - Date.parse(observation.observedAt);
            // KMA publishes the latest full hour from hh:10.
            const delayed = !Number.isFinite(age) || age < 0 || age >= 70 * 60_000;
            currentObservation = delayed ? {...observation, fallback: true} : observation;
            document.getElementById("retryCurrent").hidden = !currentObservation.fallback;
            updateOverview();
            renderCurrentObservation(currentObservation);
            updateDataFreshness(currentObservation.fetchedAt, Boolean(currentObservation.fallback));
        } catch (error) {
            if (error.name === "AbortError" || !isCurrentLoad()) return;
            document.getElementById("retryCurrent").hidden = false;
            const errorNote = document.getElementById("currentError");
            errorNote.textContent = "현재 관측을 불러오지 못했어요.";
            errorNote.hidden = false;
            if (!currentObservation && !dailyForecast) heroWeatherObservedAt.textContent = "현재 관측 자료 없음";
        } finally {
            if (isCurrentLoad()) {
                heroWeatherStatus.setAttribute("aria-busy", "false");
                pending.hidden = true;
                updateRecovery();
            }
        }
    }

    function renderCurrentObservation(observation) {
        heroWeatherCard.dataset.state = "ready";
        heroWeatherCard.hidden = false;
        heroWeatherStatus.textContent = observation.fallback ? "최근 관측" : "현재 관측";
        setHeroTemperature(observation.temperature);
        heroWeatherCondition.textContent = observation.fallback
            ? (observation.headline || "관측 기록").replace("관측 중", "관측")
            : observation.headline || "현재 관측";
        heroWeatherFeelsLike.textContent = `체감 ${formatTemperature(observation.apparentTemperature)}`;
        document.getElementById("heroWeatherHumidity").textContent = observation.humidity == null ? "습도 자료 없음" : `습도 ${observation.humidity}%`;
        heroWeatherPrecipitation.textContent = observationPrecipitationLabel(observation);
        heroWeatherWind.textContent = WeatherLetter.number(observation.windSpeed) === null
            ? "바람 자료 없음" : "바람 " + observation.windSpeed + "m/s";
        heroWeatherObservedAt.textContent = `${observation.fallback ? "최근 관측" : "관측"} ${formatIssuedAt(observation.observedAt)}`;
        document.querySelector(".weather-now-metrics").setAttribute("aria-label", "관측 지표");
        const observationIcon = weatherIconKind({
            condition: observation.headline,
            precipitation: observation.precipitationType
        });
        // No rain is an observation, not evidence of clear skies.
        setWeatherIcon(heroWeatherIcon, observationIcon === "unknown"
            && WeatherLetter.number(observation.temperature) !== null ? "observation" : observationIcon);
    }

    function observationPrecipitationLabel(observation) {
        const amount = WeatherLetter.number(observation.oneHourPrecipitation);
        const kind = ["비", "눈", "비 또는 눈", "빗방울", "빗방울·눈날림", "눈날림", "소나기"].includes(observation.precipitationType) ? observation.precipitationType : "강수";
        if (amount === null || amount < 0) {
            return kind === "강수" ? "1시간 강수량 정보 없음" : `${kind} 관측 · 강수량 정보 없음`;
        }
        return amount === 0 && kind === "강수" ? "1시간 강수량 0mm" : `1시간 ${kind} ${amount}mm`;
    }

    async function loadHourlyForecast(location, options = {}) {
        const loadVersion = options.loadVersion ?? weatherLoadVersion;
        const dayOffset = forecastDayOffset;
        const requestVersion = loadHourlyForecast.sequence = (loadHourlyForecast.sequence || 0) + 1;
        const isCurrentLoad = () => requestVersion === loadHourlyForecast.sequence && loadVersion === weatherLoadVersion
            && selectedLocation === location && forecastDayOffset === dayOffset;
        if (!isCurrentLoad()) return;
        hourlyWeather.setAttribute("aria-busy", "true");
        hoursLoading = true;
        document.getElementById("retryHourly").hidden = true;
        try {
            const params = new URLSearchParams({
                nx: location.nx,
                ny: location.ny,
                locationName: locationContext(location),
                dayOffset
            });
            if (options.forceRefresh) params.set("refresh", Date.now().toString());
            const data = await requestJson(`/api/weather/hourly?${params.toString()}`, {
                key: "hourly",
                forceRefresh: Boolean(options.forceRefresh),
                fallbackMessage: "시간별 예보를 불러오지 못했습니다."
            });
            if (!isCurrentLoad()) return;
            if (data.forecastDate && WeatherWorkspace.normalizeDate(data.forecastDate) !== localDateValue(dayOffset)) throw new Error("예보 날짜가 달라요.");
            hourlyProvenance = data.provenance;
            renderHourlyForecast(data);
            if (options.mailHour && document.activeElement === document.body && window.scrollY < 10) {
                const point = hourlyForecastHours.find(hour => hour.time === options.mailHour + ":00");
                if (point) jumpToHour(point, false);
                else showResult("메일의 해당 시각 예보가 없어 현재 확인 가능한 예보를 보여드려요.", true);
            }
            document.getElementById("retryHourly").hidden = !data.provenance?.fallback;
        } catch (error) {
            if (error.name === "AbortError" || !isCurrentLoad()) return;
            hourlySource.textContent = "시간별 예보 발표 시각 미확인";
            hourlyHeadline.textContent = "시간별 상세 예보를 잠시 사용할 수 없어요.";
            hourlyRainSummary.textContent = "재시도 필요";
            hourlyError.textContent = getNetworkError(error, "시간별 예보를 불러오지 못했어요. 잠시 후 새로고침해주세요.");
            hourlyError.hidden = false;
            document.getElementById("retryHourly").hidden = false;
            renderWeatherLetter();
        } finally {
            if (isCurrentLoad()) {
                hoursLoading = false;
                hourlyWeather.setAttribute("aria-busy", "false");
                updateOverview();
            }
        }
    }

    function renderHourlyForecast(forecast) {
        hourlyWeather.dataset.forecastDate = forecast.forecastDate || "";
        const allHours = Array.isArray(forecast.hours) ? forecast.hours : [];
        const koreaNow = koreaDateTimeParts(new Date());
        const forecastDate = WeatherWorkspace.normalizeDate(forecast.forecastDate);
        const remainingHours = forecastDayOffset === 0 && (!forecastDate || forecastDate === koreaNow.date)
            ? allHours.filter((hour) => timeToMinutes(hour.time) >= koreaNow.minutes)
            : allHours;
        hourlyHeadline.textContent = remainingHours.length
            ? (forecast.headline || "시간별 기온과 강수 예보")
            : "오늘 남은 시간의 예보가 없어요. 내일 예보를 확인해주세요.";
        hourlyForecastHours = remainingHours;
        const letter = WeatherLetter.build(dailyForecast, remainingHours, {formatTemperature, startHour: firstExpectedHour()});
        hourlyRainSummary.textContent = remainingHours.length ? letter.rain : "남은 시간 예보 없음";
        renderWeatherLetter();
        hourlyForecastExpanded = false;
        renderHourlyForecastItems();
        if (remainingHours.length) renderGoOutWindow();
        else {
            goOutWindow.hidden = true;
            goOutWindowData = null;
        }
        const provenance = forecast.provenance || {};
        hourlySource.textContent = provenance.fallback
            ? `기상청 마지막 정상자료 · ${formatIssuedAt(provenance.forecastIssuedAt)}`
            : `기상청 단기예보 · 발표 ${formatIssuedAt(provenance.forecastIssuedAt)} · 한국 시간 기준`;
        if (provenance.fetchedAt) hourlySource.textContent += " · 조회 " + formatIssuedAt(provenance.fetchedAt);
        hourlyError.hidden = true;
    }

    hourlyTrack.addEventListener("focusin", event => {
        const item = event.target.closest(".hourly-item");
        if (!item) return;
        const bounds = item.getBoundingClientRect();
        const visible = hourlyTrack.parentElement.getBoundingClientRect();
        if (bounds.left < visible.left || bounds.right > visible.right) {
            item.scrollIntoView({block: "nearest", inline: "center", behavior: "instant"});
        }
    });

    function renderHourlyForecastItems() {
        const temperatures = hourlyForecastHours.map((hour) => WeatherLetter.number(hour.temperature))
            .filter((value) => value !== null);
        if (hourlyForecastHours.length) {
            hourlyHeadline.textContent = temperatures.length
                ? `${forecastDayOffset ? "확인한 시간" : "남은 시간"} ${formatTemperature(Math.min(...temperatures))} ~ ${formatTemperature(Math.max(...temperatures))}`
                : "기온 자료가 없는 시간은 빈 구간으로 표시해요.";
        }
        const visibleHours = hourlyForecastExpanded
            ? hourlyForecastHours
            : hourlyForecastHours.slice(0, initialHourlyForecastCount);
        const fragment = document.createDocumentFragment();
        visibleHours.forEach((hour) => {
            const item = document.createElement("button");
            item.type = "button";
            item.dataset.time = hour.time;
            // The accessible name follows the visible order including wind and humidity.
            item.title = "시간별 상세 예보 열기";
            item.setAttribute("aria-haspopup", "dialog");
            item.addEventListener("click", () => showHourlyDetail(hour));
            item.addEventListener("keydown", event => {
                if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") return;
                event.preventDefault();
                const next = event.key === "ArrowRight" ? item.nextElementSibling : item.previousElementSibling;
                if (next?.matches("button.hourly-item")) next.focus();
            });
            const precipitation = String(hour.precipitation || "").trim();
            const probabilityValue = hour.precipitationProbability;
            const probability = probabilityValue === null || probabilityValue === undefined
                || String(probabilityValue).trim() === "-" ? Number.NaN : Number(probabilityValue);
            const rainRisk = /비|눈|소나기/.test(precipitation)
                || (Number.isFinite(probability) && probability >= 60);
            item.className = `hourly-item${rainRisk ? " rain-risk" : ""}`;
            const time = document.createElement("time");
            time.textContent = hour.time;
            const temperature = document.createElement("strong");
            temperature.textContent = formatTemperature(hour.temperature);
            const icon = document.createElement("span");
            icon.className = "weather-icon";
            icon.setAttribute("aria-hidden", "true");
            setWeatherIcon(icon, hourlyWeatherIconKind(hour));
            const sky = document.createElement("span");
            sky.className = "hourly-condition";
            sky.textContent = WeatherLetter.condition(hour);
            const rain = document.createElement("span");
            rain.className = "hourly-rain-probability";
            rain.textContent = Number.isFinite(probability) ? `강수 ${probability}%` : "강수 확률 정보 없음";
            const details = document.createElement("span");
            details.className = "hourly-extra";
            const humidity = hour.humidity === null || hour.humidity === undefined ? "-" : `${hour.humidity}%`;
            const wind = hour.windSpeed === null || hour.windSpeed === undefined ? "-" : `${hour.windSpeed}m/s`;
            details.textContent = `습도 ${humidity} · 바람 ${wind}`;
            details.dataset.print = (hour.humidity ?? "—") + " / " + (hour.windSpeed ?? "—");
            item.append(time, icon, temperature, sky, rain, details);
            fragment.appendChild(item);
        });
        hourlyTrack.replaceChildren(fragment);
        document.getElementById("hourlyLegend").hidden = visibleHours.length === 0;
        hourlyTrack.style.setProperty("--hour-count", String(Math.max(1, visibleHours.length)));
        renderTemperatureChart(visibleHours);
        const hasMore = hourlyForecastHours.length > initialHourlyForecastCount;
        toggleHourlyForecastButton.hidden = !hasMore;
        toggleHourlyForecastButton.setAttribute("aria-expanded", String(hourlyForecastExpanded));
        toggleHourlyForecastButton.textContent = hourlyForecastExpanded
            ? "12시간만 보기"
            : `전체 ${hourlyForecastHours.length}시간 보기`;
    }

    function renderTemperatureChart(hours) {
        const geometry = WeatherChart.layout(hours);
        if (!geometry.points.length) return;
        const ns = "http://www.w3.org/2000/svg";
        const svg = document.createElementNS(ns, "svg");
        svg.setAttribute("class", "weather-temperature-chart");
        svg.setAttribute("viewBox", `0 0 ${geometry.width} 70`);
        svg.setAttribute("preserveAspectRatio", "none");
        // Exact temperatures and times are already accessible in the adjacent text sequence.
        svg.setAttribute("aria-hidden", "true");
        const guide = document.createElementNS(ns, "path");
        guide.setAttribute("class", "temperature-guide");
        guide.setAttribute("d", `M 0 35 H ${geometry.width}`);
        svg.appendChild(guide);
        geometry.paths.forEach((value) => {
            const path = document.createElementNS(ns, "path");
            path.setAttribute("class", "temperature-line");
            path.setAttribute("d", value);
            svg.appendChild(path);
        });
        geometry.points.forEach((point) => {
            const dot = document.createElementNS(ns, "circle");
            dot.setAttribute("class", "temperature-dot");
            dot.setAttribute("cx", point.x);
            dot.setAttribute("cy", point.y);
            dot.setAttribute("r", "3");
            svg.appendChild(dot);
        });
        hourlyTrack.appendChild(svg);
    }

    function showHourlyDetail(hour) {
        const dialog = document.getElementById("hourDetailDialog");
        document.getElementById("hourDetailTitle").textContent = `${hourlyWeather.dataset.forecastDate || "선택한 날짜"} ${hour.time}`;
        document.getElementById("hourDetailLocation").textContent = `${selectedLocation.locationName} · 기상청 시간별 예보`;
        const body = document.getElementById("hourDetailBody");
        body.replaceChildren();
        const summary = document.createElement("div");
        summary.className = "compare-weather";
        const icon = document.createElement("span");
        icon.className = "weather-icon";
        icon.setAttribute("aria-hidden", "true");
        setWeatherIcon(icon, hourlyWeatherIconKind(hour));
        const temperature = document.createElement("strong");
        temperature.textContent = formatTemperature(hour.temperature);
        summary.append(icon, temperature);
        const condition = document.createElement("p");
        condition.className = "compare-condition";
        condition.textContent = WeatherLetter.condition(hour);
        const metrics = document.createElement("dl");
        metrics.className = "compare-metrics";
        const readings = [
            ["강수확률", hour.precipitationProbability, "%"],
            ["습도", hour.humidity, "%"],
            ["바람", hour.windSpeed, "m/s"]
        ];
        readings.forEach(([label, value, unit]) => {
            const dt = document.createElement("dt"), dd = document.createElement("dd");
            dt.textContent = label;
            dd.textContent = WeatherLetter.number(value) === null ? "자료 없음" : `${value}${unit}`;
            metrics.append(dt, dd);
        });
        body.append(summary, condition, metrics);
        document.getElementById("hourDetailSource").textContent = hourlySource.textContent;
        dialog.showModal();
    }

    function renderAirReadings(weather) {
        const regional = weather.airQualityStationBasis === "REGIONAL_REFERENCE";
        document.getElementById("airOverviewHeading").textContent = regional ? "시·도 참고 공기질" : "지역 공기질";
        const stationBasis = ({
            REGIONAL_REFERENCE: "현지 위험 판단에서 제외해요.",
            DISTRICT_MATCH: "같은 시군구",
            LOCATION_MATCH: "지역명 일치",
            UNAVAILABLE: "측정소 미확인"
        })[weather.airQualityStationBasis] || "측정 위치에 따라 공기질이 다를 수 있어요.";
        const airStates = {UNAVAILABLE: "측정 자료 조회 실패", DELAYED: "측정 지연 · 이전 관측",
            UNKNOWN_TIME: "측정 시각 미확인", PARTIAL: "측정 자료 일부 없음",
            OBSERVATION_ONLY: "최근 관측 · 선택일의 예보가 아니에요"};
        document.getElementById("retryAir").hidden = !["UNAVAILABLE","PARTIAL","DELAYED","UNKNOWN_TIME"].includes(weather.airQualityStatus);
        weatherAir.hidden = weather.airQualityStatus === "CURRENT";
        weatherAir.textContent = airStates[weather.airQualityStatus] || cleanWeatherLabel(weather.airQualitySummary, "측정 자료 없음");
        const timeLabel = weather.airQualityStatus === "UNKNOWN_TIME" ? "원문 시각" : "관측";
        document.getElementById("airObservationContext").textContent = weather.airQualityObservedAt && weather.airQualityObservedAt !== "-"
            ? `${timeLabel} ${formatIssuedAt(weather.airQualityObservedAt)} · ${stationBasis}` : stationBasis;
        const readings = [
            ["미세먼지 · PM10", weather.pm10Value, weather.pm10Grade],
            ["초미세먼지 · PM2.5", weather.pm25Value, weather.pm25Grade]
        ];
        const labels = {1: "좋음", 2: "보통", 3: "나쁨", 4: "매우 나쁨"};
        document.getElementById("airReadings").replaceChildren(...readings.map(([label, value, grade]) => {
            const item = document.createElement("div");
            item.className = "air-reading";
            const number = WeatherLetter.number(value);
            const usable = !["UNAVAILABLE","DELAYED","UNKNOWN_TIME"].includes(weather.airQualityStatus);
            item.dataset.grade = usable && number !== null && number >= 0 ? String(grade) : "unknown";
            const title = document.createElement("span");
            title.textContent = label;
            const reading = document.createElement("strong");
            reading.textContent = number !== null && number >= 0 ? String(number) : "—";
            if (number !== null && number >= 0) {
                const unit = document.createElement("small"); unit.textContent = "µg/m³"; reading.appendChild(unit);
            }
            const status = document.createElement("em");
            status.textContent = number === null || number < 0 ? "측정 자료 없음" : usable ? (labels[grade] || "등급 자료 없음") : "최신 등급 미확인";
            item.append(title, reading, status);
            return item;
        }));
    }

    function koreaDateTimeParts(date) {
        const parts = new Intl.DateTimeFormat("en-US", {
            timeZone: "Asia/Seoul",
            year: "numeric",
            month: "2-digit",
            day: "2-digit",
            hour: "2-digit",
            minute: "2-digit",
            hourCycle: "h23"
        }).formatToParts(date).reduce((result, part) => {
            if (part.type !== "literal") result[part.type] = part.value;
            return result;
        }, {});
        return {
            date: `${parts.year}-${parts.month}-${parts.day}`,
            minutes: Number(parts.hour) * 60 + Number(parts.minute)
        };
    }

    function weatherIconKind(source) {
        const condition = [source?.condition, source?.skyDescription, source?.weatherMood, source?.sky]
            .filter(Boolean).join(" ");
        const precipitation = String(source?.precipitation || "");
        if (/눈|진눈깨비|snow/i.test(`${condition} ${precipitation}`)) return "snow";
        if (/비|빗방울|소나기|rain/i.test(`${condition} ${precipitation}`)) return "rain";
        if (/구름많|구름 조금|partly/i.test(condition)) return "partly-cloudy";
        if (/흐림|cloud|구름/i.test(condition)) return "cloudy";
        if (/맑|clear|sun/i.test(condition)) return "sunny";
        return "unknown";
    }

    function hourlyWeatherIconKind(source) {
        const kind = weatherIconKind(source);
        const match = /^(\d{2}):[0-5]\d$/.exec(String(source?.time || ""));
        const hour = match ? Number(match[1]) : -1;
        // A clock-based illustration, not a calculated sunrise/sunset or moon phase.
        const night = hour >= 0 && hour <= 23 && (hour < 6 || hour >= 20);
        if (night && kind === "sunny") return "clear-night";
        if (night && kind === "partly-cloudy") return "partly-cloudy-night";
        return kind;
    }

    function cleanWeatherLabel(value, fallback = "정보 없음") {
        const clean = String(value || "")
            .replace(/[\u{1F300}-\u{1FAFF}\u{2600}-\u{27BF}\uFE0F\u200D]/gu, "")
            .replace(/\s+/g, " ")
            .trim();
        return clean || fallback;
    }

    function setWeatherIcon(container, kind) {
        const icons = {
            sunny: '<svg viewBox="0 0 48 48" focusable="false"><circle cx="24" cy="24" r="8"/><path d="M24 4v6m0 28v6M4 24h6m28 0h6M9.9 9.9l4.2 4.2m19.8 19.8 4.2 4.2m0-28.2-4.2 4.2M14.1 33.9l-4.2 4.2"/></svg>',
            "clear-night": '<svg viewBox="0 0 48 48" focusable="false"><path d="M32 7a17 17 0 1 0 9 25A18 18 0 0 1 32 7Z"/></svg>',
            "partly-cloudy-night": '<svg viewBox="0 0 48 48" focusable="false"><path d="M30 4a12 12 0 0 0-11 17m20-5a12 12 0 0 1-9-12M11 38h25a7 7 0 0 0 0-14 10 10 0 0 0-19-1A7 7 0 0 0 11 38Z"/></svg>',
            "partly-cloudy": '<svg viewBox="0 0 48 48" focusable="false"><circle cx="31" cy="15" r="7"/><path d="M31 3v4m0 16v4m-12-12h4m16 0h4m-20.5-8.5 2.8 2.8m11.4 11.4 2.8 2.8m0-17-2.8 2.8m-11.4 11.4-2.8 2.8M11 36h25a7 7 0 0 0 0-14 10 10 0 0 0-19-1A7 7 0 0 0 11 36Z"/></svg>',
            cloudy: '<svg viewBox="0 0 48 48" focusable="false"><path d="M10 36h26a8 8 0 0 0 .4-16 11 11 0 0 0-21-1A8.5 8.5 0 0 0 10 36Z"/></svg>',
            rain: '<svg viewBox="0 0 48 48" focusable="false"><path d="M10 29h26a8 8 0 0 0 .4-16 11 11 0 0 0-21-1A8.5 8.5 0 0 0 10 29Z"/><path d="m16 35-2 5m11-5-2 5m11-5-2 5"/></svg>',
            snow: '<svg viewBox="0 0 48 48" focusable="false"><path d="M10 28h26a8 8 0 0 0 .4-16 11 11 0 0 0-21-1A8.5 8.5 0 0 0 10 28Z"/><path d="M16 35v7m-3.5-3.5h7m8-3.5v7m-3.5-3.5h7m8-3.5v7m-3.5-3.5h7"/></svg>',
            observation: '<svg viewBox="0 0 48 48" focusable="false"><path d="M20 29V10a5 5 0 0 1 10 0v19a10 10 0 1 1-10 0Z"/><path d="M25 16v19m10-21h5m-5 8h5"/><circle cx="25" cy="36" r="3"/></svg>',
            unknown: '<svg viewBox="0 0 48 48" focusable="false"><circle cx="24" cy="24" r="15"/><path d="M19.5 19a4.7 4.7 0 1 1 8.1 3.2c-2.1 2-3.6 2.8-3.6 5.3m0 4.5h.01"/></svg>'
        };
        const resolvedKind = icons[kind] ? kind : "unknown";
        container.dataset.kind = resolvedKind;
        container.innerHTML = icons[resolvedKind];
    }

    /**
     * Turns a long hourly list into one decision: the least risky contiguous
     * window for an ordinary outing. It is intentionally transparent and
     * deterministic; no additional API or personal data is required.
     */
    function renderGoOutWindow() {
        goOutWindowData = null;
        goOutWindow.hidden = !dailyForecast && !hourlyForecastHours.length;
        goOutWindowTrack.hidden = true;
        goOutWindowTrack.replaceChildren();
        const points = dailyForecast?.outlook || [];
        const stale = usingSnapshot || dailyForecast?.morning?.fallbackData || hourlyProvenance?.fallback;
        const unverified = !latestWarnings || ["UNKNOWN_REGION", "UNAVAILABLE"].includes(latestWarnings.status);
        const conflict = WeatherLetter.sourceConflict(dailyForecast, hourlyProvenance, latestWarnings);
        const loading = dailyLoading || hoursLoading || !latestWarnings || warningBanner.getAttribute("aria-busy") === "true";
        const hold = loading ? "예보와 기상특보를 다시 확인하고 있어요."
            : stale ? "저장된 예보예요. 최신 예보와 기상특보를 확인해 주세요."
            : unverified ? "기상특보를 확인할 수 없어요. 기상청에서 다시 확인해 주세요."
            : conflict;
        renderOutingAdvice(dailyForecast?.[previewPeriod.toLowerCase()], hold);
        const candidate = hold ? null : WeatherLetter.bestWindow(hourlyForecastHours, points);
        goOutWindowScore.hidden = !candidate;
        goOutWindowTitle.textContent = "연속 3시간 외출 비교";
        goOutWindowConfidence.textContent = "각 구간의 가장 낮은 시간별 점수로 비교해요.";
        useGoOutWindow.hidden = subscribeGoOutWindow.hidden = !candidate;
        goOutWindowPacking.textContent = "";
        const alertNote = document.getElementById("goOutWindowAlert");
        alertNote.hidden = !candidate;
        if (!candidate) {
            goOutWindowTime.textContent = loading ? "확인 중" : "추천 보류";
            const times = new Set(hourlyForecastHours.map(hour => hour.time));
            const reasons = points.filter(point => times.has(point.time) && point.holdReason).map(point => point.holdReason);
            goOutWindowReason.textContent = loading ? "예보와 특보를 확인하고 있어요."
                : stale ? "이전 자료로는 외출을 추천하지 않아요."
                : unverified ? "기상특보를 확인할 수 없어요."
                : conflict || [...new Set(reasons)].slice(0, 3).join(" · ") || "연속된 3시간의 자료가 부족해요.";
            return;
        }
        goOutWindowData = {...candidate, forecastDate: localDateValue(forecastDayOffset)};
        const reminder = recommendedReminder(candidate.start);
        subscribeGoOutWindow.textContent = "매일 " + reminder.time + " 알림 설정";
        alertNote.textContent = "출발 30분 전 기준 · " + reminder.first + "부터 매일 (한국 시간)" +
            (reminder.first >= goOutWindowData.forecastDate + " " + candidate.start ? " · 이번 외출 전에는 받을 수 없어요." : "");
        goOutWindowTime.textContent = dailyForecast.dayLabel + " " + candidate.start + "–" + candidate.end;
        goOutWindowScore.textContent = "최저 " + formatScore(candidate.score);
        const temp = candidate.hours.map(hour => hour.temperature);
        goOutWindowReason.textContent = formatTemperature(Math.min(...temp)) + "–" + formatTemperature(Math.max(...temp))
            + " · 강수확률 최대 " + Math.max(...candidate.hours.map(hour => hour.precipitationProbability)) + "%";
        goOutWindowPacking.textContent = candidate.rows[0].outer + " · " + candidate.rows[0].essentials;
    }

    function timeToMinutes(value) {
        const match = String(value || "").match(/^(\d{1,2}):(\d{2})$/);
        if (!match) return Number.NaN;
        return Number(match[1]) * 60 + Number(match[2]);
    }

    function minutesToTime(totalMinutes) {
        const normalized = ((totalMinutes % 1440) + 1440) % 1440;
        return `${String(Math.floor(normalized / 60)).padStart(2, "0")}:${String(normalized % 60).padStart(2, "0")}`;
    }

    function useRecommendedWindow() {
        if (!goOutWindowData) return;
        const date = String(goOutWindowData.forecastDate || "").replace(/^(\d{4})(\d{2})(\d{2})$/, "$1-$2-$3");
        if (date) decisionDate.value = date;
        decisionTime.value = goOutWindowData.start;
        decisionDuration.value = "180";
        invalidateDecision();
        decisionWindow.hidden = false;
        const advancedTools = document.querySelector(".advanced-tools");
        if (advancedTools) advancedTools.open = true;
        decisionWindow.scrollIntoView({behavior: "smooth", block: "center"});
        showResult(`${goOutWindowData.start}–${goOutWindowData.end} 외출 창을 일정 찾기에 넣었어요.`, true);
    }

    function recommendedReminder(start) {
        const minutes = timeToMinutes(start);
        const time = minutesToTime(minutes - 30);
        const slot = minutes < 11 * 60 ? "morning" : minutes < 17 * 60 ? "afternoon" : "evening";
        return {time, slot, first: nextRegularDelivery(slot, time)};
    }

    function prepareRecommendedAlert() {
        if (!goOutWindowData) return;
        const recommendedMinutes = timeToMinutes(goOutWindowData.start);
        if (!Number.isFinite(recommendedMinutes)) {
            showResult("추천 시간을 알림으로 바꾸지 못했어요 · 예보를 새로고침해주세요.", false);
            return;
        }

        const {time: notificationTime, slot} = recommendedReminder(goOutWindowData.start);
        const period = slot[0].toUpperCase() + slot.slice(1);
        const periodLabel = period === "Morning" ? "아침" : period === "Afternoon" ? "점심" : "저녁";
        subscriptionSource = "weather_window";

        if (currentSubscriptionActive && managerControls) {
            document.getElementById(`manage${period}`).checked = true;
            document.getElementById(`manage${period}Time`).value = notificationTime;
            const managerDrawer = document.querySelector(".manager-drawer");
            if (managerDrawer) managerDrawer.open = true;
            showManagerResult(`선택한 추천 시간 기준 ${notificationTime} ${periodLabel} 알림을 준비했어요 · 저장하면 매일 같은 시각에 발송돼요.`, true);
            managerDrawer?.scrollIntoView({
                behavior: window.matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth",
                block: "center"
            });
            saveNotifications?.focus({preventScroll: true});
            return;
        }

        ["Morning", "Afternoon", "Evening"].forEach((slot) => {
            document.getElementById(`${slot.toLowerCase()}Enabled`).checked = slot === period;
        });
        document.getElementById(`${period.toLowerCase()}Time`).value = notificationTime;
        scheduleText();
        saveSubscriptionDraft();

        if (!signedIn) {
            openSubscriptionPanel();
            return;
        }
        openSubscriptionPanel({focusForm: false});
        showSubscriptionResult(`선택한 추천 시간 기준 ${notificationTime} 알림을 준비했어요 · 이메일 인증 후 매일 같은 시각에 받아볼 수 있어요.`, true);
    }

    async function loadWeatherPlanner(location, options = {}) {
        const loadVersion = options.loadVersion ?? weatherLoadVersion;
        const sequence = loadWeatherPlanner.sequence = (loadWeatherPlanner.sequence || 0) + 1;
        const isCurrentLoad = () => sequence === loadWeatherPlanner.sequence && loadVersion === weatherLoadVersion && selectedLocation === location;
        if (!isCurrentLoad()) return;
        decisionWindow.hidden = false;
        weatherPlanner.hidden = false;
        weatherPlanner.setAttribute("aria-busy", "true");
        plannerHeadline.textContent = "오늘부터 모레까지 외출 조건을 비교하고 있어요.";
        plannerRecommendation.textContent = "분석 중";
        plannerPacking.textContent = "준비물 계산 중";
        plannerQuality.textContent = "품질 확인 중";
        plannerFreshness.textContent = "신선도 확인 중";
        plannerDays.innerHTML = "";
        plannerError.hidden = true;
        document.getElementById("retryPlanner").hidden = true;
        addPlannerCalendar.disabled = true;
        try {
            const params = new URLSearchParams({
                nx: location.nx,
                ny: location.ny,
                locationName: locationContext(location),
                ageGroup: "NONE",
                gender: "NONE",
                temperatureSensitivity: document.getElementById("temperatureSensitivity").value,
                activityType: document.getElementById("activityType").value
            });
            if (options.forceRefresh) params.set("refresh", Date.now().toString());
            const data = await requestJson(`/api/weather/planner?${params.toString()}`, {
                key: "planner",
                forceRefresh: Boolean(options.forceRefresh),
                fallbackMessage: "3일 플래너를 만들지 못했습니다."
            });
            if (!isCurrentLoad()) return;
            weatherPlannerData = data;
            renderWeatherPlanner(data);
        } catch (error) {
            if (error.name === "AbortError" || !isCurrentLoad()) return;
            weatherPlannerData = null;
            plannerError.textContent = getNetworkError(error, "플래너를 계산하지 못했어요. 잠시 후 다시 시도해주세요.");
            plannerError.hidden = false;
            plannerHeadline.textContent = "3일 비교를 잠시 사용할 수 없어요.";
            plannerRecommendation.textContent = "추천 보류";
            plannerPacking.textContent = "예보 미확인";
            plannerQuality.textContent = "자료 미확인";
            plannerFreshness.textContent = "";
            document.getElementById("retryPlanner").hidden = false;
        } finally {
            if (isCurrentLoad()) weatherPlanner.setAttribute("aria-busy", "false");
        }
    }

    document.getElementById("retryPlanner").addEventListener("click", async () => {
        if (!selectedLocation) return;
        const version = weatherLoadVersion;
        await loadWeatherPlanner(selectedLocation, {forceRefresh:true, loadVersion:version});
        if (version !== weatherLoadVersion || weatherPlanner.hidden) return;
        if (document.activeElement === document.body) {
            plannerHeadline.tabIndex = -1;
            plannerHeadline.focus();
        }
    });

    function renderWeatherPlanner(planner) {
        plannerHeadline.textContent = planner.headline;
        const hasRecommendation = (planner.days || []).some(day =>
            Number.isFinite(day.bestPeriodScore) && day.bestPeriodScore >= 0 && ["MORNING","AFTERNOON","EVENING"].includes(day.bestPeriod));
        plannerRecommendation.textContent = hasRecommendation ? `${planner.recommendedDayLabel} ${planner.recommendedPeriodLabel} 참고` : (planner.days || []).some(day => Number.isFinite(day.averageScore) && day.averageScore >= 0)
            ? "추천 시간 없음" : "비교 자료 부족";
        plannerPacking.textContent = (planner.packingChecklist || []).join(" · ");
        plannerDays.innerHTML = "";
        const provenance = planner.provenance || {};
        const qualityLabel = provenance.qualityStatus === "VERIFIED" ? "확인한 항목"
            : provenance.qualityStatus === "PARTIAL" ? "일부 자료 보완 필요" : provenance.fallback ? "이전 자료" : "일부 누락";
        plannerQuality.textContent = `${qualityLabel} · 자료 완전성 ${provenance.completenessPercent == null ? "미확인" : provenance.completenessPercent + "%"} · 3일 09·12·21시의 기온·하늘·강수형태·강수확률·습도·바람 기준. 특보와 공기질 제외`;
        plannerFreshness.textContent = provenance.fallback
            ? "원천 장애로 마지막 정상자료 제공"
            : `발표 ${formatIssuedAt(provenance.forecastIssuedAt)}`;
        plannerSource.textContent = provenance.sourceName || "기상청 단기예보";
        plannerSource.href = provenance.sourceUrl || "https://www.weather.go.kr";
        (planner.days || []).forEach((day) => {
            const card = document.createElement("article");
            card.className = `planner-day${day.dayLabel === planner.recommendedDayLabel ? " recommended" : ""}`;
            const top = document.createElement("div");
            top.className = "planner-day-top";
            const label = document.createElement("strong");
            label.textContent = day.dayLabel;
            const score = document.createElement("span");
            score.className = "planner-score";
            score.textContent = day.averageScore >= 0 ? "대표시각 평균 " + formatScore(day.averageScore) : "자료 부족";
            top.append(label, score);
            const title = document.createElement("h3");
            title.textContent = day.bestPeriod === "UNAVAILABLE" || Number(day.bestPeriodScore) < 0
                ? (day.bestPeriodLabel || "추천 보류") : `${day.bestPeriodLabel} ${{MORNING:"09",AFTERNOON:"12",EVENING:"21"}[day.bestPeriod]}시 · ${formatScore(day.bestPeriodScore)}`;
            const metrics = document.createElement("small");
            metrics.textContent = "대표시각 " + formatTemperatureText(day.temperatureRange) + " · " + day.rainSummary;
            const action = document.createElement("p");
            action.textContent = day.keyAction;
            card.append(top, title, metrics, action);
            plannerDays.appendChild(card);
        });
        addPlannerCalendar.disabled = !hasRecommendation;
    }

    async function loadWeatherDecision() {
        invalidateDecision();
        if (!decisionDate.value || !decisionTime.value || !decisionDate.checkValidity() || !decisionTime.checkValidity()) {
            const invalidDate = !decisionDate.value || !decisionDate.checkValidity();
            decisionError.textContent = invalidDate ? "오늘부터 모레 사이의 날짜를 선택해주세요." : "희망 출발 시각을 입력해주세요.";
            decisionError.hidden = false;
            markInvalid(invalidDate ? decisionDate : decisionTime, "decisionError");
            return;
        }
        if (!selectedLocation) {
            decisionWindow.hidden = false;
            decisionError.textContent = "먼저 날씨를 확인할 위치를 선택해주세요.";
            decisionError.hidden = false;
            return;
        }
        const location = selectedLocation;
        const loadVersion = weatherLoadVersion;
        const requestVersion = (loadWeatherDecision.requestVersion || 0) + 1;
        loadWeatherDecision.requestVersion = requestVersion;
        const isCurrentLoad = () => loadVersion === weatherLoadVersion && selectedLocation === location
            && loadWeatherDecision.requestVersion === requestVersion;
        decisionWindow.setAttribute("aria-busy", "true");
        decisionError.hidden = true;
        decisionResult.hidden = true;
        loadDecisionWindowButton.disabled = true;
        loadDecisionWindowButton.textContent = "비교 중";
        try {
            const params = new URLSearchParams({
                nx: location.nx,
                ny: location.ny,
                locationName: locationContext(location),
                targetDate: decisionDate.value,
                targetTime: decisionTime.value,
                flexMinutes: decisionFlex.value,
                temperatureSensitivity: document.getElementById("temperatureSensitivity").value,
                activityType: document.getElementById("activityType").value,
                durationMinutes: decisionDuration.value
            });
            const data = await requestJson(`/api/weather/decision-window?${params.toString()}`, {
                key: "decision",
                fallbackMessage: "최적 출발 시간을 계산하지 못했습니다."
            });
            if (!isCurrentLoad()) return;
            weatherDecisionData = data;
            renderWeatherDecision(data);
        } catch (error) {
            if (error.name === "AbortError" || !isCurrentLoad()) return;
            weatherDecisionData = null;
            decisionError.textContent = getNetworkError(error, "추천 시간을 계산하지 못했어요. 날짜와 시간을 다시 확인해주세요.");
            decisionError.hidden = false;
        } finally {
            if (isCurrentLoad()) {
                decisionWindow.setAttribute("aria-busy", "false");
                loadDecisionWindowButton.disabled = false;
                loadDecisionWindowButton.textContent = "최적 시간 찾기";
            }
        }
    }

    function renderDecisionBasis(decision) {
        const entries = (decision.candidates || []).filter(item => {
            const basis = item.scoreBasis;
            return basis && Array.isArray(basis.factors) && Number.isFinite(Date.parse(basis.forecastAt))
                && Number.isFinite(basis.base) && Number.isFinite(basis.floor) && item.score >= 0;
        });
        decisionBasis.hidden = !entries.length;
        if (!entries.length) return;
        const {base, floor} = entries[0].scoreBasis;
        decisionScoreRule.textContent = `${base}점에서 위험 요인별로 감점해요. 최저 점수는 ${floor}점이에요. `
            + "구간에서 가장 낮은 점수를 써요. 특보가 적용되면 점수와 관계없이 추천을 보류해요.";
        const rows = entries.map(item => {
            const basis = item.scoreBasis;
            const at = koreaDateTimeParts(new Date(basis.forecastAt));
            const time = (decision.targetDate === at.date ? "" : at.date + " ") + minutesToTime(at.minutes);
            const row = document.createElement("li");
            const heading = document.createElement("strong");
            heading.textContent = `${item.start} 출발 · ${formatScore(item.score)}`;
            row.appendChild(heading);
            if (time !== item.start || decision.durationMinutes > 60) {
                const reference = document.createElement("span");
                reference.textContent = time + " 예보 기준";
                row.appendChild(reference);
            }
            if (!basis.factors.length) row.append("감점 항목 없음");
            for (const factor of basis.factors) {
                const reason = document.createElement("span");
                reason.textContent = factor.label + " · " + factor.scoreImpact + "점 감점";
                if (factor.evidence && factor.evidence !== factor.label && !["RAIN", "SNOW"].includes(factor.code)) {
                    reason.textContent += " (" + formatTemperatureText(factor.evidence) + ")";
                }
                row.appendChild(reason);
                if (factor.code === "AIR_QUALITY" && basis.airObservation) {
                    const source = document.createElement("span");
                    const {stationLabel, observedAt} = basis.airObservation;
                    source.textContent = stationLabel + " · 관측 " + formatIssuedAt(observedAt);
                    row.appendChild(source);
                }
            }
            return row;
        });
        decisionScoreRows.replaceChildren(...rows);
    }

    function renderWeatherDecision(decision) {
        const valid = Boolean(decision.recommendedStart && decision.recommendedEnd && decision.recommendedScore >= 0);
        addDecisionCalendar.disabled = !valid;
        decisionHeadline.textContent = decision.targetDate + " · " + decision.headline;
        decisionRationale.textContent = "희망 " + decision.requestedStart + " · " + formatTemperatureText(decision.rationale)
            + " · 점수는 구간 중 가장 낮은 시간 기준";
        decisionImprovement.textContent = !valid ? "추천 보류" : decision.improvementPoints > 0
            ? `희망 시각보다 ${decision.improvementPoints}점 높음`
            : `추천 ${decision.recommendedScore}점`;
        decisionPacking.textContent = (decision.packingChecklist || []).join(" · ");
        renderDecisionBasis(decision);
        decisionCandidates.innerHTML = "";
        (decision.candidates || []).forEach((candidate) => {
            const card = document.createElement("article");
            card.className = `decision-candidate${candidate.recommended ? " recommended" : ""}`;
            const time = document.createElement("strong");
            time.textContent = `${candidate.start}–${candidate.end <= candidate.start ? "다음 날 " : ""}${candidate.end}${candidate.recommended ? " · 추천" : ""}`;
            const score = document.createElement("span");
            const warnings = candidate.warnings || [];
            const firstIsAlert = warnings.some(alert => candidate.holdReason?.startsWith(alert.title));
            const reason = firstIsAlert ? "기상특보" : candidate.holdReason;
            score.textContent = reason ? "추천 보류 · " + reason : "외출 " + formatScore(candidate.score);
            const weather = document.createElement("span");
            const pop = WeatherLetter.probability(candidate.precipitationProbability);
            const wind = WeatherLetter.number(candidate.windSpeed);
            const departure = [formatTemperature(candidate.temperature)];
            if (Number.isFinite(candidate.apparentTemperature)) {
                departure.push("체감 " + formatTemperature(candidate.apparentTemperature));
            }
            weather.textContent = [candidate.condition || "날씨 자료 없음", ...departure,
                pop === null ? "강수확률 미확인" : "강수 최대 " + pop + "%",
                wind === null ? "바람 미확인" : "바람 최대 " + wind + "m/s"].join(" · ");
            card.append(time, score);
            for (const alert of warnings) {
                const notice = document.createElement("span");
                notice.textContent = alert.title + (alert.confirmed ? "" : " (세부 구역 확인 필요)")
                    + " · 발효 " + formatIssuedAt(alert.effectiveAt);
                card.appendChild(notice);
            }
            card.appendChild(weather);
            decisionCandidates.appendChild(card);
        });
        decisionResult.hidden = false;
    }

    function saveCalendar(event, prefix) {
        const calendar = WeatherWorkspace.calendar(event);
        if (!calendar) {
            showResult("추천 시간을 다시 계산한 뒤 캘린더에 저장해 주세요.", false);
            return;
        }
        const url = URL.createObjectURL(new Blob([calendar], {type: "text/calendar;charset=utf-8"}));
        const link = document.createElement("a");
        link.href = url;
        link.download = prefix + "-" + event.date.replaceAll("-", "") + ".ics";
        link.click();
        window.setTimeout(() => URL.revokeObjectURL(url), 1000);
    }

    function downloadDecisionCalendar() {
        const plan = weatherDecisionData;
        if (!plan?.recommendedStart || !selectedLocation || addDecisionCalendar.disabled) return;
        saveCalendar({
            date: plan.targetDate, start: plan.recommendedStart, end: plan.recommendedEnd,
            name: selectedLocation.locationName, title: "외출 일정",
            description: plan.headline + " " + formatTemperatureText(plan.rationale) +
                " 챙길 것 " + (plan.packingChecklist || []).join(", ")
        }, "weather-safe-window");
    }

    function formatIssuedAt(value) {
        if (!value || value === "-") return "시각 확인 필요";
        const date = new Date(value);
        if (Number.isNaN(date.getTime())) return "시각 미확인";
        return new Intl.DateTimeFormat("ko-KR", {
            timeZone: "Asia/Seoul", hourCycle: "h23", month: "short", day: "numeric", hour: "2-digit", minute: "2-digit"
        }).format(date);
    }

    function downloadPlannerCalendar() {
        if (!weatherPlannerData || !selectedLocation || addPlannerCalendar.disabled) return;
        const day = weatherPlannerData.days.find(row => row.dayLabel === weatherPlannerData.recommendedDayLabel);
        const times = {MORNING:["09:00","10:00"], AFTERNOON:["12:00","13:00"], EVENING:["21:00","22:00"]};
        const range = day && times[day.bestPeriod];
        if (!range || day.bestPeriodScore < 0) return;
        saveCalendar({
            date: day.forecastDate, start: range[0], end: range[1], name: selectedLocation.locationName,
            title: "추천 외출 시간", description: weatherPlannerData.headline + " " + day.keyAction
        }, "weather-plan");
    }

    function renderDailyInsight() {
        dailyInsight.hidden = false;
        dailyPeriods.hidden = false;
        dailyPeriodsHeadingWrap.hidden = false;
        dailyPeriodsHeading.textContent = `${dailyForecast.dayLabel || "오늘"} 시간대별 예보`;
        dailyInsightLabel.textContent = `${dailyForecast.dayLabel || "오늘"} 예보 요약`;
        dailyHeadline.textContent = dailyForecast.headline || "시간대별 예보를 확인해보세요.";
        dailyTrend.textContent = formatTemperatureText(dailyForecast.temperatureTrend || "");
        dailyRain.textContent = dailyForecast.rainSummary || "";
        renderWeatherLetter();

        const periods = [
            ["MORNING", "아침", dailyForecast.morning],
            ["AFTERNOON", "점심", dailyForecast.afternoon],
            ["EVENING", "저녁", dailyForecast.evening]
        ];
        dailyPeriods.innerHTML = "";
        periods.forEach(([code, label, weather]) => {
            const button = document.createElement("button");
            button.type = "button";
            button.className = `daily-period-card${code === previewPeriod ? " selected" : ""}`;
            button.dataset.period = code;
            button.setAttribute("aria-pressed", String(code === previewPeriod));
            const labelElement = document.createElement("span");
            labelElement.className = "daily-period-label";
            labelElement.textContent = label + " " + ({MORNING:"09",AFTERNOON:"12",EVENING:"21"})[code] + "시";
            const iconElement = document.createElement("span");
            iconElement.className = "daily-period-icon";
            iconElement.setAttribute("aria-hidden", "true");
            setWeatherIcon(iconElement, weatherIconKind(weather));
            const summaryElement = document.createElement("strong");
            summaryElement.className = "daily-period-temperature";
            summaryElement.textContent = formatTemperature(weather?.tmp);
            const rainElement = document.createElement("small");
            rainElement.className = "daily-period-summary";
            const probability = weather?.pop === null || weather?.pop === undefined
                || String(weather.pop).trim() === "-" ? "강수 자료 없음" : `강수 ${weather.pop}%`;
            rainElement.textContent = `${WeatherLetter.condition(weather)} · ${probability}`;
            button.append(labelElement, iconElement, summaryElement, rainElement);
            button.addEventListener("click", () => selectPreviewPeriod(code));
            dailyPeriods.appendChild(button);
        });
    }

    function selectPreviewPeriod(period) {
        previewPeriod = period;
        document.querySelectorAll(".period-tab").forEach((tab) => {
            const selected = tab.dataset.period === period;
            tab.classList.toggle("selected", selected);
            tab.setAttribute("aria-pressed", String(selected));
        });
        document.querySelectorAll(".daily-period-card").forEach((card) => {
            const selected = card.dataset.period === period;
            card.classList.toggle("selected", selected);
            card.setAttribute("aria-pressed", String(selected));
        });
        renderSelectedPeriod(selectedLocation);
        updateOverview();
    }

    function renderSelectedPeriod(location) {
        const property = previewPeriod === "MORNING"
            ? "morning"
            : previewPeriod === "AFTERNOON" ? "afternoon" : "evening";
        if (!dailyForecast) return;
        const weather = dailyForecast[property];
        if (!weather) return;
        renderWeatherPreview(location, weather);
        document.querySelectorAll(".daily-period-card").forEach((card) => {
            const selected = card.dataset.period === previewPeriod;
            card.classList.toggle("selected", selected);
            card.setAttribute("aria-pressed", String(selected));
        });
    }

    async function shareCurrentWeather() {
        if (!selectedLocation || !dailyForecast) {
            showResult("지역의 예보를 확인한 뒤 공유할 수 있어요.", false);
            return;
        }
        const region = WeatherWorkspace.shareRegion(selectedLocation);
        const date = localDateValue(forecastDayOffset);
        const title = region + " · " + date + " 날씨";
        const text = [
            title, usingSnapshot || dailyForecast.morning?.fallbackData ? "이전 예보 · 최신 자료를 확인해 주세요." : "",
            warningBanner.querySelector("b")?.textContent,
            document.getElementById("heroTemperatureRange").textContent,
            document.getElementById("rangeSource").textContent,
            document.getElementById("nextPrecipitation").textContent.replace("→", "").trim(),
            "기상청 발표 " + formatIssuedAt(dailyForecast.morning?.forecastIssuedAt),
            "날씨한편에서 확인하기"
        ].filter(Boolean).join("\n");
        const url = buildWeatherShareUrl(region, date);
        try {
            if (navigator.share) {
                await navigator.share({title, text, url});
                return;
            }
            await navigator.clipboard.writeText(text + "\n" + url);
            shareWeather.textContent = "복사됨";
            window.setTimeout(() => shareWeather.textContent = "공유", 1600);
        } catch (error) {
            if (error.name !== "AbortError") showResult("공유 내용을 복사하지 못했어요. 브라우저 권한을 확인해 주세요.", false);
        }
    }

    function buildWeatherShareUrl(region, date) {
        const url = new URL(window.location.origin + window.location.pathname);
        url.search = new URLSearchParams({
            source: "share", location: region, nx: selectedLocation.nx, ny: selectedLocation.ny,
            date, day: forecastDayOffset, period: previewPeriod
        });
        return url.toString();
    }

    function restoreSharedWeather() {
        const mail = window.location.hash.startsWith("#forecast?");
        const params = new URLSearchParams(mail ? window.location.hash.slice("#forecast?".length) : window.location.search);
        if (!mail && params.get("source") !== "share") return;
        const nx = Number(params.get("nx"));
        const ny = Number(params.get("ny"));
        const latitude = params.has("lat") ? Number(params.get("lat")) : null;
        const longitude = params.has("lng") ? Number(params.get("lng")) : null;
        const requestedLocationName = (params.get("location") || "공유 위치").trim().slice(0, 100);
        const locationName = requestedLocationName || "공유 위치";
        if (!Number.isInteger(nx) || nx < 1 || nx > 149
            || !Number.isInteger(ny) || ny < 1 || ny > 253) return;

        const shared = WeatherWorkspace.shareDate(params);
        forecastDayOffset = shared.offset;
        const mailHour = mail && !shared.expired && /^(?:[01]\d|2[0-3])$/.test(params.get("hour")) ? params.get("hour") : null;
        const requestedPeriod = mailHour ? (Number(mailHour) < 11 ? "MORNING" : Number(mailHour) < 17 ? "AFTERNOON" : "EVENING")
            : shared.expired ? null : params.get("period");
        previewPeriod = ["MORNING", "AFTERNOON", "EVENING"].includes(requestedPeriod)
            ? requestedPeriod : WeatherLetter.defaultPeriod(forecastDayOffset);
        selectedLocation = {
            locationName,
            regionName: locationName,
            latitude: latitude !== null && Number.isFinite(latitude) ? latitude : null,
            longitude: longitude !== null && Number.isFinite(longitude) ? longitude : null,
            nx,
            ny
        };
        locationQuery.value = locationName;
        syncLocationSearchControls();
        locationMeta.textContent = (mail ? "메일 수신 지역 · " : "공유받은 위치 · ") + locationName;
        document.querySelectorAll(".day-tab").forEach((tab) => {
            const selected = Number(tab.dataset.dayOffset) === forecastDayOffset;
            tab.classList.toggle("selected", selected);
            tab.setAttribute("aria-pressed", String(selected));
        });
        document.querySelectorAll(".period-tab").forEach((tab) => {
            const selected = tab.dataset.period === previewPeriod;
            tab.classList.toggle("selected", selected);
            tab.setAttribute("aria-pressed", String(selected));
        });
        loadWeatherPreview(selectedLocation, {mailHour});
        if (shared.expired) showResult((mail ? "메일의 날짜" : "공유받은 날짜") + "가 예보 범위를 벗어나 오늘 날씨를 보여드려요.", true);
    }

    function restoreManagementLink() {
        const key = "weather.manage.return";
        const requested = window.location.hash === "#manage-subscription";
        let pending = false;
        try {
            const time = Number(sessionStorage.getItem(key));
            pending = time > 0 && Date.now() >= time && Date.now() - time < 30 * 60_000;
            if (signedIn || requested) sessionStorage.removeItem(key);
        } catch { /* Direct links work even when storage is blocked. */ }
        if (!requested && !(pending && signedIn && !selectedLocation)) return false;
        if (requested) window.history.replaceState(window.history.state, "", location.pathname + location.search);
        if (signedIn) {
            const manager = document.querySelector(".manager-drawer");
            manager.open = true;
            manager.querySelector("summary").focus();
            manager.scrollIntoView({block:"start", behavior:"instant"});
        } else {
            const loginDialog = document.getElementById("manageLogin");
            document.getElementById("manageLoginAction").addEventListener("click", () => {
                try { sessionStorage.setItem(key, String(Date.now())); } catch { /* Storage may be blocked. */ }
            });
            loginDialog.showModal();
        }
        return true;
    }

    function renderWeatherPreview(location, weather) {
        const theme = weather.weatherTheme || "mild";
        document.body.dataset.weatherTheme = theme;
        heroWeatherCard.dataset.state = "ready";
        heroWeatherCard.dataset.weather = theme;
        heroWeatherCard.hidden = false;
        if (forecastDayOffset !== 0 || !currentObservation) {
            heroWeatherLocation.textContent = localPlaceName(location) || "선택한 위치";
            setHeroTemperature(weather.tmp);
            document.querySelector(".weather-now-metrics").setAttribute("aria-label", "예보 지표");
            const condition = WeatherLetter.condition(weather);
            heroWeatherCondition.textContent = condition;
            heroWeatherStatus.textContent = cleanWeatherLabel(weather.forecastLabel, forecastDayOffset === 0 ? "오늘 예보" : "예보");
            heroWeatherFeelsLike.textContent = weather.personalizedFeelsLikeTemperature == null
                ? "체감 자료 없음" : "예상 체감 " + formatTemperature(weather.personalizedFeelsLikeTemperature);
            document.getElementById("heroWeatherHumidity").textContent = weather.reh == null || weather.reh === "-" ? "습도 자료 없음" : `습도 ${weather.reh}%`;
            heroWeatherPrecipitation.textContent = WeatherLetter.probability(weather.pop) === null
                ? "강수 확률 정보 없음" : `강수 확률 ${weather.pop}%`;
            heroWeatherWind.textContent = WeatherLetter.number(weather.wsd) === null
                ? "바람 정보 없음" : `바람 ${weather.wsd}m/s`;
            heroWeatherObservedAt.textContent = (weather.fallbackData || usingSnapshot ? "이전 자료 · " : "") + "예보 발표 " + formatIssuedAt(weather.forecastIssuedAt);
            // The forecast can arrive while the independent observation request is still in flight.
            document.getElementById("currentPending").hidden = heroWeatherStatus.getAttribute("aria-busy") !== "true";
            setWeatherIcon(heroWeatherIcon, weatherIconKind(weather));
        }
        weatherPreview.className = `weather-preview weather-${theme}`;
        weatherPreviewTitle.textContent = weather.forecastLabel || "날씨 예보";
        const condition = WeatherLetter.condition(weather);
        const temperatureRange = [
            weather.tmx && weather.tmx !== "-" ? `최고 ${formatTemperature(weather.tmx)}` : "",
            weather.tmn && weather.tmn !== "-" ? `최저 ${formatTemperature(weather.tmn)}` : ""
        ].filter(Boolean).join(" · ");
        weatherPreviewMain.textContent = [condition, temperatureRange].filter(Boolean).join(" · ");
        updateDataFreshness(weather.dataFetchedAt, Boolean(weather.fallbackData));
        document.getElementById("scorePeriod").textContent = (weather.forecastLabel || "선택 시각") + " · 외출 점수";
        weatherAirStation.textContent = weather.airQualityStation && weather.airQualityStation !== "-"
            ? "에어코리아 · " + (weather.airQualityStationLabel || weather.airQualityStation + " 측정소")
            : "에어코리아";
        renderAirReadings(weather);
        uvDisplay.textContent = weather.uvDisplay || "-";
        uvAdvice.textContent = weather.uvAdvice || "자외선 정보를 확인해주세요.";
        pollenDisplay.textContent = weather.pollenDisplay || "-";
        pollenAdvice.textContent = weather.pollenAdvice || "꽃가루 정보를 확인해주세요.";
        styleHeadline.textContent = (weather.forecastLabel || "대표 시각") + " · " + WeatherLetter.condition(weather);
        styleSummary.textContent = weather.essentials || "기온과 강수를 확인하세요.";
        styleTop.textContent = weather.topAdvice || "-";
        styleBottom.textContent = weather.bottomAdvice || "-";
        styleFootwear.textContent = weather.footwearAdvice || "-";
        styleOuter.textContent = weather.outerAdvice || "-";
        styleColor.textContent = weather.colorPalette || "-";
        styleCaution.textContent = weather.styleCaution || "-";
        actionUmbrella.textContent = weather.umbrellaAdvice || "확인 필요";
        actionMask.textContent = weather.maskAdvice || "확인 필요";
    }

    function renderOutingAdvice(weather, hold) {
        if (!weather) return;
        if (hold) {
            outingScore.textContent = "—";
            outingScoreLabel.textContent = "추천 보류";
            dailyHeadline.textContent = "외출 추천을 보류해요.";
            weatherDecisionHeadline.textContent = "외출 전 확인이 필요해요";
            weatherDecisionDetail.textContent = hold;
            weatherDetail.textContent = WeatherLetter.condition(weather);
            personalizationSummary.textContent = weather.personalizationSummary || "외출 판단 기준";
            decisionExplanation.textContent = "같은 발표 시각의 예보와 지역 특보를 확인한 뒤 비교해요.";
            riskFactorList.replaceChildren();
            safetySummary.textContent = "최신 예보와 특보를 확인해 주세요.";
            actionOutdoor.textContent = "기상특보 확인 필요";
            return;
        }
        dailyHeadline.textContent = dailyForecast.headline || "시간대별 예보를 확인해보세요.";
        outingScore.textContent = formatScore(weather.outingScore);
        outingScoreLabel.textContent = weather.outingScoreLabel || "-";
        weatherDecisionHeadline.textContent = weather.decisionHeadline || "외출 참고 정보";
        weatherDecisionDetail.textContent = formatTemperatureText(weather.outingScoreAdvice || weather.decisionDetail || "날씨를 확인해보세요.");
        weatherDetail.textContent = formatTemperatureText(weather.detailedWeatherMessage || weather.summaryMessage || "예보를 확인하세요.");
        personalizationSummary.textContent = weather.personalizationSummary || "기본 외출 기준으로 분석했습니다.";
        decisionExplanation.textContent = formatTemperatureText(weather.decisionExplanation || "선택한 날씨의 판단 근거를 확인하세요.");
        renderRiskFactors(weather.riskFactors || []);
        safetySummary.textContent = weather.safetySummary || "추가 생활안전 정보 없음";
        actionOutdoor.textContent = weather.outdoorAdvice || "확인 필요";
    }

    function renderRiskFactors(factors) {
        riskFactorList.replaceChildren();
        if (!factors.length) {
            const empty = document.createElement("div");
            empty.className = "risk-factor-empty";
            const dot = document.createElement("span");
            dot.className = "risk-factor-dot";
            dot.setAttribute("aria-hidden", "true");
            const copy = document.createElement("span");
            copy.textContent = "현재 선택 기준에서 점수를 낮추는 뚜렷한 위험 요인이 없습니다.";
            empty.append(dot, copy);
            riskFactorList.appendChild(empty);
            return;
        }

        factors.slice(0, 4).forEach((factor) => {
            const item = document.createElement("article");
            item.className = "risk-factor";
            item.dataset.severity = factor.severity || "LOW";

            const dot = document.createElement("span");
            dot.className = "risk-factor-dot";
            dot.setAttribute("aria-hidden", "true");

            const copy = document.createElement("div");
            const title = document.createElement("strong");
            title.textContent = factor.label || "날씨 변수";
            const evidence = document.createElement("span");
            evidence.textContent = formatTemperatureText(factor.evidence || "");
            const action = document.createElement("small");
            action.textContent = formatTemperatureText(factor.action || "");
            copy.append(title, evidence, action);

            const impact = document.createElement("span");
            impact.className = "risk-factor-impact";
            impact.textContent = `-${factor.scoreImpact || 0}점`;
            impact.setAttribute("aria-label", `외출 점수 ${factor.scoreImpact || 0}점 감소`);
            item.append(dot, copy, impact);
            riskFactorList.appendChild(item);
        });
    }

    function invalidateRoute() {
        updateScheduleNote();
        routeVersion += 1;
        requestControllers.get("route")?.abort();
        routeData = null;
        routeResult.hidden = true;
        document.getElementById("routeError").hidden = true;
        loadRouteBriefingButton.disabled = false;
        loadRouteBriefingButton.textContent = "경로 분석";
    }

    function renderRouteBriefing(briefing) {
        routeHeadline.textContent = briefing.headline;
        routePlaces.textContent = "예상 " + briefing.durationLabel + " · " + briefing.distanceLabel + " · 한국 시간";
        routeMetrics.replaceChildren();
        routeChecklist.replaceChildren();
        for (const [label, place, at, weather] of [
            ["출발", briefing.origin, briefing.departureAt, briefing.originWeather],
            ["도착", briefing.destination, briefing.arrivalAt, briefing.destinationWeather]
        ]) {
            const item = document.createElement("div");
            item.className = "route-metric";
            const title = document.createElement("strong");
            title.textContent = label + " " + at.replace("T", " ").slice(0, 16) + " · " + place.locationName;
            const conditions = document.createElement("span");
            conditions.className = "route-conditions";
            const probability = WeatherLetter.probability(weather.pop);
            const values = [WeatherLetter.condition(weather), formatTemperature(weather.tmp),
                probability === null ? "확률 미확인" : "강수확률 " + probability + "%"];
            for (const value of values) {
                if (conditions.childNodes.length) conditions.append(" · ");
                const detail = document.createElement("em");
                detail.textContent = value;
                conditions.appendChild(detail);
            }
            const data = document.createElement("span");
            const hour = weather.time?.length === 4 ? weather.time.slice(0, 2) + "시 예보" : "시각 미확인";
            data.textContent = [hour, weather.holdReason, weather.fallbackData && "이전 자료",
                "발표 " + formatIssuedAt(weather.forecastIssuedAt)].filter(Boolean).join(" · ");
            item.append(title, conditions, data);
            routeMetrics.appendChild(item);
        }
        for (const text of briefing.checklist || []) {
            const item = document.createElement("li");
            item.textContent = temperatureUnit === "F" && text.includes("기온 차")
                ? text.replace(/(\d+(?:\.\d+)?)°C/g, (_, n) => (Number(n) * 1.8).toFixed(1).replace(/\.0$/, "") + "°F")
                : formatTemperatureText(text);
            routeChecklist.appendChild(item);
        }
        routeResult.hidden = false;
    }

    async function loadRouteBriefing() {
        invalidateRoute();
        const version = routeVersion;
        const input = id => document.getElementById(id);
        const origin = routeChoices.get(routeOrigin);
        const destination = routeChoices.get(routeDestination);
        const originQuery = origin?.query || routeOrigin.value.trim();
        const destinationQuery = destination?.query || routeDestination.value.trim();
        const errorBox = input("routeError");
        const targetDate = input("routeDate").value, departureTime = input("routeTime").value;
        if (!originQuery || !destinationQuery || !targetDate || !departureTime
                || !input("routeDuration").checkValidity() || !input("routeDate").checkValidity()) {
            const [field, message] = !originQuery ? [routeOrigin, "출발지를 입력해주세요."]
                : !destinationQuery ? [routeDestination, "목적지를 입력해주세요."]
                : !targetDate || !input("routeDate").checkValidity() ? [input("routeDate"), "오늘부터 모레 사이의 출발일을 선택해주세요."]
                : !departureTime ? [input("routeTime"), "출발 시각을 입력해주세요."]
                : [input("routeDuration"), "이동 시간은 1~1440분으로 입력해주세요."];
            errorBox.textContent = message;
            errorBox.hidden = false;
            markInvalid(field, "routeError");
            return;
        }
        loadRouteBriefingButton.disabled = true;
        loadRouteBriefingButton.textContent = "분석 중";
        try {
            const params = new URLSearchParams({originQuery, destinationQuery, targetDate, departureTime});
            if (origin) params.set("originChoice", origin.id);
            if (destination) params.set("destinationChoice", destination.id);
            if (input("routeDuration").value) params.set("durationMinutes", input("routeDuration").value);
            const briefing = await requestJson("/api/routes/briefing?" + params, {
                key: "route", forceRefresh: true,
                fallbackMessage: "장소를 확인하거나 이동 시간을 직접 입력해주세요."
            });
            if (version !== routeVersion) return;
            routeData = briefing;
            renderRouteBriefing(briefing);
        } catch (error) {
            if (error.name === "AbortError" || version !== routeVersion) return;
            errorBox.textContent = getNetworkError(error, "이동 시간을 직접 입력하거나 출발지와 목적지를 다시 확인해주세요.");
            errorBox.hidden = false;
        } finally {
            if (version === routeVersion) {
                loadRouteBriefingButton.disabled = false;
                loadRouteBriefingButton.textContent = "경로 분석";
            }
        }
    }

    function reloadPreviewIfReady() {
        if (selectedLocation) {
            weatherPlannerData = null;
            loadWeatherPreview(selectedLocation);
        }
    }

    const managerControls = document.getElementById("managerControls");
    const managerSummary = document.getElementById("managerSummary");
    const managerResult = document.getElementById("managerResult");
    const saveNotifications = document.getElementById("saveNotifications");
    const saveSmartAlerts = document.getElementById("saveSmartAlerts");
    const cancelSubscription = document.getElementById("cancelSubscription");
    const deletePersonalData = document.getElementById("deletePersonalData");

    if (managerControls) {
        loadCurrentSubscription();
        const actions = [
            [document.getElementById("pauseSubscription"), togglePause],
            [document.getElementById("updateLocation"), changeDeliveryLocation],
            [saveNotifications, updateNotifications], [saveSmartAlerts, updateSmartAlerts],
            [cancelSubscription, cancelCurrentSubscription], [deletePersonalData, deleteCurrentUserData],
            [document.getElementById("retrySubscription"), loadCurrentSubscription],
            [document.getElementById("deleteVerification"), removeVerificationRecord]
        ];
        // Do not let a late PATCH repopulate a cleared account after DELETE.
        for (const [button, action] of actions) {
            button.addEventListener("click", async () => {
                if (managing || submissionInFlight) return;
                managing = true;
                managerControls.setAttribute("aria-busy", "true");
                for (const [control] of actions) control.disabled = true;
                try {
                    await action();
                } finally {
                    managing = false;
                    for (const [control] of actions) control.disabled = false;
                    managerControls.setAttribute("aria-busy", "false");
                }
            });
        }
    }

    async function changeDeliveryLocation() {
        if (!subscriptionRecord) return;
        if (!selectedLocation) return openLocationSearch();
        const location = selectedLocation;
        const name = locationContext(location);
        if (!window.confirm("수신 지역을 변경할까요?\n" + name)) return;
        const button = document.getElementById("updateLocation");
        button.disabled = true;
        try {
            const response = await accountFetch("/api/users/location", {
                method:"PATCH", headers: {"Content-Type":"application/json"},
                body: JSON.stringify({email:subscriptionRecord.email, locationName:name, nx:location.nx,ny:location.ny,
                    latitude:location.latitude, longitude:location.longitude})
            });
            const result = await response.json();
            if (!response.ok) throw new Error(getApiError(result, "수신 지역을 바꾸지 못했어요."));
            await reflectSubscription(result, "수신 지역 변경 완료 · " + result.locationName);
        } catch (error) {
            showManagerResult(getNetworkError(error, "수신 지역 변경을 다시 시도해주세요."), false);
        } finally {button.disabled = false;}
    }

    async function togglePause() {
        const button = document.getElementById("pauseSubscription");
        if (!subscriptionRecord) return;
        const pause = !subscriptionRecord.paused;
        button.disabled = true;
        try {
            const response = await accountFetch("/api/users/me/pause?paused=" + pause, {method:"PATCH"});
            const result = await response.json();
            if (!response.ok) throw new Error(getApiError(result,"구독 상태를 바꾸지 못했어요."));
            await reflectSubscription(result, result.message);
        } catch (error) {
            showManagerResult(getNetworkError(error, "구독 상태 변경을 다시 시도해주세요."), false);
        } finally {button.disabled = false;}
    }

    function renderSubscription(data) {
        subscriptionRecord = data;
        document.getElementById("deleteVerification").hidden = true;
        const state = data.paused ? "일시정지" : data.subscribed ? "수신 중" : "해지됨";
        const stopped = !data.paused && !data.subscribed;
        managerSummary.textContent = [state, data.email, data.locationName].join(" · ");
        if (!emailInput.value) emailInput.value = data.email || "";
        if (!document.getElementById("name").value) document.getElementById("name").value = data.name || "";
        for (const id of ["saveNotifications","saveSmartAlerts","cancelSubscription","updateLocation","pauseSubscription"]) {
            document.getElementById(id).hidden = stopped;
        }
        document.getElementById("pauseSubscription").textContent = data.paused ? "수신 재개" : "일시정지";
        document.getElementById("startMail").textContent = stopped ? "다시 구독" : "내 구독";
        document.getElementById("openSubscribeNav").textContent = stopped ? "이메일로 받기" : "내 구독";
        if (!stopped) subscribeDrawer.open = false;
        document.getElementById("manageMorning").checked = data.morningEnabled;
        document.getElementById("manageAfternoon").checked = data.afternoonEnabled;
        document.getElementById("manageEvening").checked = data.eveningEnabled;
        document.getElementById("manageMorningTime").value = normalizeTimeInput(data.morningTime, "06:30");
        document.getElementById("manageAfternoonTime").value = normalizeTimeInput(data.afternoonTime, "11:30");
        document.getElementById("manageEveningTime").value = normalizeTimeInput(data.eveningTime, "18:30");
        document.getElementById("manageSmartAlert").checked = data.smartAlertEnabled;
        document.getElementById("manageRainAlert").checked = data.rainAlertEnabled;
        document.getElementById("manageTemperatureAlert").checked = data.temperatureAlertEnabled;
        document.getElementById("manageAirQualityAlert").checked = data.airQualityAlertEnabled;
        document.getElementById("manageWindAlert").checked = data.windAlertEnabled;
        managerControls.dataset.status = stopped ? "stopped" : "active";
        managerControls.hidden = false;
        currentSubscriptionActive = !stopped;
    }

    async function reflectSubscription(result, message) {
        // The mutation is committed even when the following owner lookup fails.
        renderSubscription(result);
        document.getElementById("nextDeliveryAt").textContent = result.subscribed ? "발송 현황 확인 중" : "예약된 메일이 없어요";
        document.getElementById("recentDeliveryAttempts").replaceChildren();
        await loadCurrentSubscription(message);
    }

    async function loadCurrentSubscription(confirmation = "") {
        if (typeof confirmation !== "string") {
            confirmation = "";
            managerResult.textContent = "";
            managerResult.className = "result";
        }
        const version = ++subscriptionLoadVersion;
        deliveryLoadVersion++;
        document.getElementById("retrySubscription").hidden = true;
        try {
            const response = await accountFetch("/api/users/me", {cache:"no-store"});
            if (version !== subscriptionLoadVersion) return;
            if (response.status === 204 || response.status === 404) {
                subscriptionRecord = null;
                managerControls.hidden = true;
                document.getElementById("deleteVerification").hidden = false;
                managerSummary.textContent = "등록된 구독이 없어요. 지역을 선택한 뒤 이메일로 받기를 눌러주세요.";
                currentSubscriptionActive = false;
                return;
            }
            const data = await response.json();
            if (!response.ok) throw new Error(getApiError(data, "구독 정보를 불러오지 못했습니다."));
            if (version !== subscriptionLoadVersion) return;
            renderSubscription(data);
            loadDeliveryOverview();
            if (confirmation) showManagerResult(confirmation, true);
            if (!selectedLocation && data.nx && data.ny && (data.subscribed || data.paused)) {
                document.getElementById("temperatureSensitivity").value = data.temperatureSensitivity || "NONE";
                document.getElementById("activityType").value = data.activityType || "DAILY";
                selectedLocation = {
                    locationName: data.locationName,
                    latitude: data.latitude,
                    longitude: data.longitude,
                    nx: data.nx,
                    ny: data.ny
                };
                locationQuery.value = data.locationName;
                syncLocationSearchControls();
                locationMeta.textContent = `내 구독 위치: ${data.locationName}`;
                await loadWeatherPreview(selectedLocation);
            }
        } catch (error) {
            if (version !== subscriptionLoadVersion) return;
            document.getElementById("retrySubscription").hidden = false;
            if (subscriptionRecord) {
                document.getElementById("nextDeliveryAt").textContent = "발송 현황을 다시 확인해주세요.";
            }
            showManagerResult(confirmation
                ? confirmation + " 최신 발송 현황을 불러오지 못했어요. 구독 정보를 다시 확인해주세요."
                : getNetworkError(error, "구독 정보를 불러오지 못했어요. 로그인 상태를 확인해주세요."), false);
        }
    }

    async function loadDeliveryOverview() {
        const version = ++deliveryLoadVersion;
        const nextDelivery = document.getElementById("nextDeliveryAt");
        const recentDelivery = document.getElementById("recentDeliveryAttempts");
        try {
            const response = await accountFetch("/api/users/me/delivery", {cache: "no-store"});
            const data = await response.json().catch(() => ({}));
            if (version !== deliveryLoadVersion || !subscriptionRecord) return;
            if (!response.ok) throw new Error(getApiError(data, "발송 현황을 불러오지 못했습니다.", response.status));
            const formatKoreaTime = (value) => new Intl.DateTimeFormat("ko-KR", {
                timeZone: "Asia/Seoul", month: "long", day: "numeric", weekday: "short",
                hour: "numeric", minute: "2-digit", hour12: false
            }).format(new Date(value));
            nextDelivery.textContent = data.subscribed && data.nextScheduledAt
                ? `${formatKoreaTime(data.nextScheduledAt)} 예정`
                : "예약된 메일이 없어요";
            recentDelivery.replaceChildren();
            const attempts = Array.isArray(data.recentAttempts) ? data.recentAttempts : [];
            if (!attempts.length) {
                const empty = document.createElement("li");
                empty.textContent = "아직 발송 기록이 없어요.";
                recentDelivery.appendChild(empty);
            }
            attempts.forEach((attempt) => {
                const item = document.createElement("li");
                const label = {SUCCESS:"메일 서버 인수", FAILED:"발송 실패"}[attempt.status] || "전송 상태 미확인";
                item.textContent = formatKoreaTime(attempt.sentAt) + " · " + label + " · " + (attempt.locationName || "선택 위치");
                recentDelivery.appendChild(item);
            });
        } catch (error) {
            if (version !== deliveryLoadVersion || !subscriptionRecord) return;
            nextDelivery.textContent = "지금은 발송 현황을 확인할 수 없어요";
            document.getElementById("retrySubscription").hidden = false;
            recentDelivery.replaceChildren();
        }
    }

    async function updateNotifications() {
        if (!validateDeliveryTimes(true)) return;
        saveNotifications.disabled = true;
        try {
            const response = await accountFetch("/api/users/me/notifications", {
                method: "PATCH",
                headers: {"Content-Type": "application/json"},
                body: JSON.stringify({
                    morningEnabled: document.getElementById("manageMorning").checked,
                    afternoonEnabled: document.getElementById("manageAfternoon").checked,
                    eveningEnabled: document.getElementById("manageEvening").checked,
                    morningTime: normalizeTimeInput(document.getElementById("manageMorningTime").value, "06:30"),
                    afternoonTime: normalizeTimeInput(document.getElementById("manageAfternoonTime").value, "11:30"),
                    eveningTime: normalizeTimeInput(document.getElementById("manageEveningTime").value, "18:30")
                })
            });
            const data = await response.json();
            if (!response.ok) throw new Error(getApiError(data, "알림 시간을 저장하지 못했습니다."));
            subscriptionRecord = data;
            document.getElementById("manageMorning").checked = data.morningEnabled;
            document.getElementById("manageAfternoon").checked = data.afternoonEnabled;
            document.getElementById("manageEvening").checked = data.eveningEnabled;
            document.getElementById("manageMorningTime").value = normalizeTimeInput(data.morningTime, "06:30");
            document.getElementById("manageAfternoonTime").value = normalizeTimeInput(data.afternoonTime, "11:30");
            document.getElementById("manageEveningTime").value = normalizeTimeInput(data.eveningTime, "18:30");
            showManagerResult(data.message, true);
            await loadDeliveryOverview();
        } catch (error) {
            showManagerResult(getNetworkError(error, "알림 시간을 저장하지 못했어요. 잠시 후 다시 시도해주세요."), false);
        } finally {
            saveNotifications.disabled = false;
        }
    }

    async function cancelCurrentSubscription() {
        if (!window.confirm("이 계정의 모든 정기 메일과 위험 알림을 해지할까요?")) {
            return;
        }
        cancelSubscription.disabled = true;
        try {
            const response = await accountFetch("/api/users/me/subscription", {method: "DELETE"});
            const data = await response.json();
            if (!response.ok) throw new Error(getApiError(data, "구독을 해지하지 못했습니다."));
            await reflectSubscription(data, "정기 메일과 위험 알림을 해지했어요. 저장 정보는 아래에서 삭제할 수 있어요.");
        } catch (error) {
            showManagerResult(getNetworkError(error, "구독을 해지하지 못했어요. 잠시 후 다시 시도해주세요."), false);
            cancelSubscription.disabled = false;
        }
    }

    function showManagerResult(message, ok) {
        managerResult.textContent = message;
        managerResult.className = ok ? "result ok" : "result error";
    }

    function getApiError(data, fallback, responseStatus = null) {
        const rawMessage = data && data.message ? String(data.message).trim() : "";
        const code = String(data?.code || "");
        const status = Number(responseStatus || data?.status || 0);
        let message = rawMessage || fallback;

        if (code === "RATE_LIMITED") {
            message = "요청이 잠시 많아요 · 1분 후 다시 시도해주세요.";
        } else if (code === "DATABASE_UNAVAILABLE") {
            message = "서버가 잠시 바빠요 · 잠시 후 다시 시도해주세요.";
        } else if (code === "VERIFICATION_COOLDOWN") {
            message = rawMessage || "인증번호를 너무 자주 요청했어요 · 잠시 후 다시 시도해주세요.";
        } else if (status === 401 || code === "UNAUTHORIZED") {
            message = "먼저 로그인을 완료해주세요.";
        } else if (code === "ACCESS_DENIED" && !/(로그인|이메일|인증|계정)/.test(rawMessage)) {
            message = "로그인 계정과 이메일 인증을 확인해주세요.";
        } else if (status >= 500 && !rawMessage) {
            message = "서버가 잠시 바빠요 · 잠시 후 다시 시도해주세요.";
        }

        return data?.requestId
            ? `${message} 문제가 계속되면 오류 코드 ${data.requestId}를 알려주세요.`
            : message;
    }

    async function updateSmartAlerts() {
        saveSmartAlerts.disabled = true;
        try {
            const response = await accountFetch("/api/users/me/smart-alerts", {
                method: "PATCH",
                headers: {"Content-Type": "application/json"},
                body: JSON.stringify({
                    smartAlertEnabled: document.getElementById("manageSmartAlert").checked,
                    rainAlertEnabled: document.getElementById("manageRainAlert").checked,
                    temperatureAlertEnabled: document.getElementById("manageTemperatureAlert").checked,
                    airQualityAlertEnabled: document.getElementById("manageAirQualityAlert").checked,
                    windAlertEnabled: document.getElementById("manageWindAlert").checked
                })
            });
            const data = await response.json();
            if (!response.ok) throw new Error(getApiError(data, "날씨 위험 알림을 저장하지 못했습니다."));
            showManagerResult(data.message, true);
        } catch (error) {
            showManagerResult(getNetworkError(error, "날씨 위험 알림을 저장하지 못했어요. 잠시 후 다시 시도해주세요."), false);
        } finally {
            saveSmartAlerts.disabled = false;
        }
    }

    const locationComparison = WeatherCompare.init({
        locations: () => [selectedLocation, ...readSavedLocations(), ...readFavoriteLocations()],
        day: () => forecastDayOffset,
        request: requestJson,
        cancel: key => requestControllers.get(key)?.abort(),
        temperature: formatTemperature,
        issued: formatIssuedAt,
        icon: (container, hour) => setWeatherIcon(container, hourlyWeatherIconKind(hour)),
        condition: WeatherLetter.condition,
        difference: value => (temperatureUnit === "F" ? Math.abs(value * 1.8) : Math.abs(value)).toFixed(1).replace(/\.0$/, "") + "°" + temperatureUnit,
        search: () => { compareSearch = true; openLocationSearch(); },
        select: (location, dayOffset) => {
            forecastDayOffset = dayOffset;
            previewPeriod = WeatherLetter.defaultPeriod(dayOffset);
            document.querySelectorAll(".day-tab").forEach(tab => {
                const selected = Number(tab.dataset.dayOffset) === dayOffset;
                tab.classList.toggle("selected", selected);
                tab.setAttribute("aria-pressed", String(selected));
            });
            selectStoredLocation(location);
        }
    });
    document.addEventListener("click", event => {
        const switcher = document.querySelector(".place-switcher");
        if (switcher?.open && !switcher.contains(event.target)) switcher.open = false;
        const settings = document.querySelector(".weather-display-options");
        if (settings.open && !settings.contains(event.target)) settings.open = false;
    });

    const hourDetailDialog = document.getElementById("hourDetailDialog");
    document.getElementById("closeHourDetail").addEventListener("click", () => hourDetailDialog.close());
    hourDetailDialog.addEventListener("click", event => { if (event.target === hourDetailDialog) hourDetailDialog.close(); });
    renderFavoriteLocations();
    restoreSharedWeather();
    if (!restoreManagementLink()) {
        if (!selectedLocation) restoreSubscriptionDraft();
        restoreLastLocation();
    }
    scheduleText();
    renderPlaceShortcuts();
    if ("serviceWorker" in navigator) {
        window.addEventListener("load", () => navigator.serviceWorker.register("/service-worker-v18.js", {updateViaCache: "none"}).catch(() => {
            // Private browsing can deny worker registration. The online UI still works.
        }));
    }

    function clearChallenge() {
        window.clearTimeout(expiryTimer);
        verificationVersion++;
        verificationExpiresAt = verificationResendUntil = 0;
        verificationRequestedEmail = emailVerificationToken = "";
        emailVerificationTokenInput.value = emailVerificationCodeInput.value = "";
        emailVerificationCodePanel.hidden = true;
        emailVerificationCodeInput.disabled = false;
        confirmEmailVerificationButton.textContent = "번호 확인";
        confirmEmailVerificationButton.disabled = true;
        setEmailVerificationState("이메일 인증을 시작하려면 번호를 받아주세요.", "pending");
        updateVerificationRequestButton();
        updateSubscriptionSubmitState();
        try { sessionStorage.removeItem(subscriptionDraftKey); } catch { /* Storage may be unavailable. */ }
    }

    async function removeVerificationRecord() {
        if (!window.confirm("현재 계정의 이메일 인증 기록을 삭제할까요? 받은 번호는 사용할 수 없게 됩니다.")) return;
        const button = document.getElementById("deleteVerification");
        button.disabled = true;
        try {
            const response = await accountFetch("/api/users/me/verification", {method: "DELETE"});
            if (!response.ok) {
                const data = await response.json().catch(() => ({}));
                throw new Error(getApiError(data, "인증 기록을 삭제하지 못했어요. 다시 확인해주세요.", response.status));
            }
            const cooldown = Math.ceil((verificationResendUntil - Date.now()) / 1000);
            clearChallenge();
            if (cooldown > 0) startVerificationResendCooldown(cooldown);
            emailInput.value = "";
            showManagerResult("신청 전 이메일 인증 기록과 이 탭의 구독 초안을 지웠어요.", true);
        } catch (error) {
            showManagerResult(getNetworkError(error, "인증 기록 삭제 결과를 확인하지 못했어요."), false);
        } finally {
            button.disabled = false;
        }
    }

    async function deleteCurrentUserData() {
        if (!window.confirm("현재 계정의 모든 구독과 발송·인증 기록을 삭제할까요? 되돌릴 수 없어요.\n이 기기의 저장 장소와 최근 검색은 남아요.")) return;
        deletePersonalData.disabled = true;
        try {
            const response = await accountFetch("/api/users/me/data", {method: "DELETE"});
            if (!response.ok) {
                const data = await response.json();
                throw new Error(getApiError(data, "개인정보를 삭제하지 못했습니다."));
            }
            subscriptionLoadVersion += 1;
            deliveryLoadVersion += 1;
            document.getElementById("recentDeliveryAttempts").replaceChildren();
            document.getElementById("nextDeliveryAt").textContent = "예약 없음";
            document.getElementById("deleteVerification").hidden = false;
            subscriptionRecord = null;
            emailVerificationToken = "";
            verificationRequestedEmail = "";
            emailVerificationTokenInput.value = "";
            signupForm.reset();
            clearChallenge();
            scheduleText();
            updateSubscriptionSubmitState();
            try {sessionStorage.removeItem(subscriptionDraftKey);} catch {}
            managerSummary.textContent = "등록된 구독 없음";
            document.getElementById("startMail").textContent = "구독하기";
            document.getElementById("openSubscribeNav").textContent = "이메일로 받기";
            showManagerResult("구독 정보와 발송·인증 기록을 삭제했습니다.", true);
            managerControls.hidden = true;
            currentSubscriptionActive = false;
        } catch (error) {
            showManagerResult(getNetworkError(error, "개인정보를 삭제하지 못했어요. 잠시 후 다시 시도해주세요."), false);
            deletePersonalData.disabled = false;
        }
    }
})();
