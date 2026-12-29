package com.example.WebSideProject.dto;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Pure, deterministic editing of source weather into an email-sized daily letter. */
public record WeatherMailBriefingDto(
        String dateLabel,
        String editionLabel,
        String summaryLabel,
        String forecastTimeLabel,
        String displayTimeLabel,
        String headline,
        String temperature,
        String condition,
        String temperatureSummary,
        String precipitationSummary,
        String airQualitySummary,
        List<Hour> hours,
        String hourlyNotice,
        List<Detail> details,
        String issuedAtLabel,
        String fetchedAtLabel,
        String hourlySourceLabel,
        boolean fallback
) {
    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter DATE_LABEL = DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN);
    private static final DateTimeFormatter SOURCE_TIME = DateTimeFormatter.ofPattern("M월 d일 HH:mm");
    private static final String MISSING = "자료 없음";

    public record Hour(String time, String condition, String temperature, String precipitation) { }
    /** text remains the complete value for clients using the original mail preview. */
    public record Detail(String label, String text, String highlight) {
        public Detail(String label, String text) {
            this(label, text, "");
        }

        static Detail primary(String label, String text) {
            return new Detail(label, text, text);
        }
    }

    public List<Detail> highlights() {
        return details.stream().filter(detail -> !detail.highlight().isEmpty()).toList();
    }

    public List<Detail> references() {
        return details.stream().filter(detail -> !detail.text().equals(detail.highlight())).toList();
    }

    private record TimedHour(LocalTime time, HourlyWeatherDto.Hour source) { }

    /** -1 means no supported, date-matching hourly request can be made. */
    public static int hourlyDayOffset(WeatherDto weather, Clock clock) {
        LocalDate date = parseDate(weather.getDate());
        if (date == null) return -1;
        long days = ChronoUnit.DAYS.between(LocalDate.now(clock.withZone(KOREA_ZONE)), date);
        return days >= 0 && days <= 2 ? (int) days : -1;
    }

    public static WeatherMailBriefingDto from(WeatherDto forecast, HourlyWeatherDto hourly, Clock clock) {
        Objects.requireNonNull(forecast, "weather");
        Objects.requireNonNull(clock, "clock");
        LocalDateTime now = LocalDateTime.now(clock.withZone(KOREA_ZONE));
        LocalDate targetDate = parseDate(forecast.getDate());
        LocalTime targetTime = parseTime(forecast.getTime());
        var hourlySource = hourly == null ? null : hourly.provenance();
        boolean issueMismatch = hourly != null && differentIssues(forecast.getForecastIssuedAt(),
                hourlySource == null ? null : hourlySource.forecastIssuedAt());
        boolean staleHours = hourlySource != null && hourlySource.fallback() && !forecast.isFallbackData();
        List<TimedHour> upcoming = issueMismatch || staleHours ? List.of() : upcoming(hourly, targetDate, now);
        WeatherDto weather = alignRepresentative(forecast, targetTime, upcoming);
        List<Hour> hours = upcoming.stream().limit(6).map(point -> new Hour(
                point.time().format(DateTimeFormatter.ofPattern("HH:mm")),
                point.source().getCondition(),
                number(point.source().temperature(), "°C"),
                point.source().precipitationProbability() == null
                        ? MISSING : "강수 " + point.source().precipitationProbability() + "%"
        )).toList();

        List<Detail> details = new ArrayList<>();
        WarningReport report = weather.getWarningReport();
        if (report != null && !report.alerts().isEmpty()) {
            for (WarningReport.Alert alert : report.alerts()) {
                String zone = present(alert.area()) ? alert.area() : "구역 미확인";
                String scope = alert.confirmed() && present(report.region()) ? report.region() : zone;
                String timing = alert.announcedAt() == null && alert.effectiveAt() == null
                        ? "발표·발효 미확인" + (report.bulletinAt() == null ? "" : " · 현황 발표 " + sourceTime(report.bulletinAt()))
                        : "발표 " + sourceTime(alert.announcedAt()) + " · 발효 " + sourceTime(alert.effectiveAt());
                String ends = alert.endsAt() == null ? "" : " · 종료 " + sourceTime(alert.endsAt());
                String local = alert.confirmed() && present(report.region()) ? report.region() + " · " : "";
                details.add(new Detail(alert.title() + (alert.confirmed() ? "" : " · 적용 구역 확인 필요"),
                        scope + " · " + timing + ends + " · 현황 기준 " + sourceTime(report.referenceAt())
                                + (scope.equals(zone) ? "" : " · 발표 구역 " + zone),
                        local + timing + ends));
            }
        } else if (weather.isOfficialWarningRisk()) {
            details.add(new Detail("기상특보", weather.getWeatherWarningTitle()
                    + (present(weather.getWeatherWarningDetails()) ? " · " + weather.getWeatherWarningDetails() : ""),
                    weather.getWeatherWarningTitle()));
        } else {
            details.add(Detail.primary("기상특보", report != null && "NONE".equals(report.status())
                    ? "해당 지역 특보 없음 · 현황 기준 " + sourceTime(report.referenceAt())
                    : "특보 현황 미확인 · 기상청에서 최신 정보를 확인해 주세요."));
        }
        if (weather.getRangeSource() != null) {
            var source = weather.getRangeSource();
            details.add(new Detail("하루 " + source.fields(), "기상청 발표 " + sourceTime(source.issuedAt())
                    + " · 조회 " + sourceTime(source.fetchedAt())));
        }
        boolean elapsed = targetDate != null && (targetDate.isBefore(now.toLocalDate()) ||
                targetTime != null && targetDate.atTime(targetTime).isBefore(now.truncatedTo(ChronoUnit.MINUTES)));
        String packing = packing(weather, upcoming, targetDate, elapsed);
        if (!packing.isBlank()) {
            details.add(Detail.primary("옷차림과 남은 시간 준비물", packing));
        }
        if (numeric(weather.getWsd()) || numeric(weather.getReh())) {
            details.add(new Detail("바람과 습도", "바람 " + metric(weather.getWsd(), "m/s")
                    + " · 습도 " + metric(weather.getReh(), "%")));
        }
        if (present(weather.getAirQualityStation()) || numeric(weather.getPm10Value()) || numeric(weather.getPm25Value())) {
            String measured = sourceTime(weather.getAirQualityObservedAt());
            String basis = switch (weather.getAirQualityStationBasis()) {
                case "REGIONAL_REFERENCE" -> " · 같은 시·도의 참고 자료로, 현지 위험 판단에는 쓰지 않아요.";
                case "DISTRICT_MATCH" -> " · 같은 시군구 관측";
                default -> "";
            };
            String time = MISSING.equals(measured) ? "측정 시각 미확인"
                    : ("UNKNOWN_TIME".equals(weather.getAirQualityStatus()) ? "원문 시각 " : "측정 ") + measured;
            details.add(new Detail("공기질 수치", "미세먼지 " + metric(weather.getPm10Value(), "㎍/㎥")
                    + " · 초미세먼지 " + metric(weather.getPm25Value(), "㎍/㎥")
                    + " · " + weather.getAirQualityStationLabel() + " · " + time + basis));
        }
        if (weather.getUvIndex() >= 0) {
            details.add(new Detail("자외선", weather.getUvDisplay()));
        }

        if (weather.isPollenRisk()) {
            details.add(Detail.primary("꽃가루", weather.getPollenDisplay() + " · " + weather.getPollenAdvice()));
        }

        boolean hasReadings = hours.stream().anyMatch(WeatherMailBriefingDto::hasReading);
        String hourlyNotice = staleHours
                ? "이전 자료로만 확인돼 시간별 예보를 제외했어요. 최신 예보는 사이트에서 확인해 주세요."
                : issueMismatch
                ? "발표 시각이 바뀌었거나 확인되지 않아 시간별 예보를 제외했어요. 최신 예보는 사이트에서 확인해 주세요."
                : weather != forecast
                ? "같은 시각의 자료가 달라 시간별 예보를 기준으로 기온과 준비물을 정리했어요. 한국 시간 기준이에요."
                : !hasReadings
                ? targetDate != null && targetDate.isBefore(now.toLocalDate())
                    ? "지난 날짜의 예보예요. 최신 시간별 예보는 사이트에서 확인해 주세요."
                    : "앞으로의 시간별 예보를 불러오지 못했어요."
                : "시간별 예보는 해당 시각의 예상값이에요. 모든 시각은 한국 시간(KST)이에요.";
        String range = numeric(weather.getTmn()) || numeric(weather.getTmx())
                ? "최저 " + metric(weather.getTmn(), "°") + " · 최고 " + metric(weather.getTmx(), "°")
                : "예보 기온 " + metric(weather.getTmp(), "°C");
        boolean fallback = weather.isFallbackData()
                || !hours.isEmpty() && hourly.provenance() != null && hourly.provenance().fallback();
        String day = relativeDay(targetDate, now.toLocalDate());
        String timeLabel = targetTime == null ? "예보 시각 확인 필요"
                : targetTime.format(DateTimeFormatter.ofPattern("HH:mm")) + " 예보";
        return new WeatherMailBriefingDto(
                targetDate == null ? "예보 날짜 확인 필요" : targetDate.format(DATE_LABEL),
                day == null ? "선택한 날의 날씨 편지" : day + "의 날씨 편지",
                day == null ? "예보 핵심" : day + "의 핵심",
                timeLabel, elapsed && targetTime != null ? "지난 " + timeLabel : timeLabel,
                headline(weather, upcoming, targetDate, targetTime, now), metric(weather.getTmp(), "°C"), weather.getCondition(),
                range, precipitationSummary(weather, upcoming), airQuality(weather), hours, hourlyNotice,
                List.copyOf(details), sourceTime(weather.getForecastIssuedAt()), sourceTime(weather.getDataFetchedAt()),
                !hours.isEmpty() && hourly.provenance() != null
                        ? "시간별 예보 발표 " + sourceTime(hourly.provenance().forecastIssuedAt())
                            + " · 조회 " + sourceTime(hourly.provenance().fetchedAt())
                        : "",
                fallback
        );
    }

    public String plainText(String locationName, String dashboardUrl, String unsubscribeUrl) {
        StringBuilder text = new StringBuilder("날씨한편\n").append(dateLabel).append(" · ").append(displayTimeLabel)
                .append("\n").append(locationName).append("\n\n").append(headline)
                .append("\n").append(temperature);
        if (!MISSING.equals(condition) || !MISSING.equals(temperature)) text.append(" · ").append(condition);
        if (fallback) text.append("\n").append(fallbackNotice());
        highlights().forEach(item -> text.append("\n").append(item.label()).append(": ").append(item.highlight()));
        text.append("\n기상청 특보 확인 · ").append(WarningReport.SOURCE)
                .append("\n\n").append(summaryLabel).append("\n기온: ").append(temperatureSummary)
                .append("\n강수: ").append(precipitationSummary)
                .append("\n공기질: ").append(airQualitySummary).append("\n\n앞으로의 날씨\n");
        if (isHourlyDataAvailable()) {
            hours.forEach(hour -> text.append(hour.time()).append(" · ").append(hour.condition()).append(" · ")
                    .append(hour.temperature()).append(" · ").append(hour.precipitation()).append("\n"));
        }
        text.append(hourlyNotice).append("\n");
        references().forEach(detail -> text.append("\n").append(detail.label()).append(": ").append(detail.text()));
        text.append("\n\n예보 발표: ").append(issuedAtLabel).append("\n자료 조회: ").append(fetchedAtLabel)
                .append(hourlySourceLabel.isEmpty() ? "" : "\n" + hourlySourceLabel)
                .append("\n모든 시각은 한국 시간(KST) 기준입니다.")
                .append("\n\n날씨 자세히 보기: ").append(dashboardUrl);
        if (unsubscribeUrl != null) text.append("\n날씨 알림 그만 받기: ").append(unsubscribeUrl);
        else text.append("\n관리자가 요청한 테스트 메일입니다.");
        return text.toString();
    }

    private static boolean hasReading(Hour hour) {
        return !MISSING.equals(hour.temperature()) || !MISSING.equals(hour.condition())
                || !MISSING.equals(hour.precipitation());
    }

    public boolean isHourlyDataAvailable() {
        return hours.stream().anyMatch(WeatherMailBriefingDto::hasReading);
    }

    public String getFallbackMessage() {
        return fallback ? fallbackNotice() : "";
    }

    public String fallbackNotice() {
        if (MISSING.equals(temperature) && MISSING.equals(condition) && !isHourlyDataAvailable()) {
            return "확인할 수 있는 예보가 부족해요. 최신 예보를 사이트에서 확인해 주세요.";
        }
        return "원천자료 연결이 지연되어 마지막으로 확인한 예보를 전해드려요. 발표 시각을 확인해 주세요.";
    }

    // An admin preview can combine two reads. Resolve a same-issue discrepancy
    // on a copy, so the headline and table agree without mutating the cache.
    private static WeatherDto alignRepresentative(WeatherDto original, LocalTime time, List<TimedHour> upcoming) {
        if (time == null) return original;
        for (TimedHour point : upcoming) {
            if (!point.time().equals(time)) continue;
            var hour = point.source();
            String sky = WeatherCondition.skyCode(hour.sky());
            String precipitation = WeatherCondition.precipitationCode(hour.precipitation());
            boolean differs = different(original.getTmp(), hour.temperature())
                    || different(original.getPop(), hour.precipitationProbability())
                    || different(original.getReh(), hour.humidity()) || different(original.getWsd(), hour.windSpeed())
                    || sky != null && !sky.equals(original.getSky())
                    || precipitation != null && !precipitation.equals(original.getPty());
            if (!differs) return original;
            var copy = original.toBuilder();
            if (sky != null) copy.sky(sky);
            if (precipitation != null) copy.pty(precipitation);
            if (hour.temperature() != null) copy.tmp(hour.temperature().toString());
            if (hour.precipitationProbability() != null) copy.pop(hour.precipitationProbability().toString());
            if (hour.humidity() != null) copy.reh(hour.humidity().toString());
            if (hour.windSpeed() != null) copy.wsd(hour.windSpeed().toString());
            return copy.build();
        }
        return original;
    }

    private static boolean different(String value, Number hourly) {
        return hourly != null && (!numeric(value) || Double.parseDouble(value) != hourly.doubleValue());
    }

    private static List<TimedHour> upcoming(HourlyWeatherDto hourly, LocalDate targetDate, LocalDateTime now) {
        if (hourly == null || targetDate == null || hourly.hours() == null
                || !targetDate.equals(parseDate(hourly.forecastDate())) || targetDate.isBefore(now.toLocalDate())) return List.of();
        return hourly.hours().stream().filter(Objects::nonNull)
                .map(hour -> new TimedHour(parseTime(hour.time()), hour))
                .filter(point -> point.time() != null)
                .filter(point -> targetDate.isAfter(now.toLocalDate())
                        || !point.time().isBefore(now.toLocalTime().truncatedTo(ChronoUnit.MINUTES)))
                .sorted(Comparator.comparing(TimedHour::time)).toList();
    }

    private static String headline(WeatherDto weather, List<TimedHour> upcoming,
                                   LocalDate date, LocalTime time, LocalDateTime now) {
        if (weather.isOfficialWarningRisk()) return "기상특보를 먼저 확인해 주세요.";
        TimedHour rain = upcoming.stream().filter(point -> rainRisk(point.source())).findFirst().orElse(null);
        if (rain != null) return rain.time().getHour() + "시 " + rainLabel(rain.source()) + " · 외출 준비를 확인하세요.";
        boolean selectedForecastUpcoming = date != null && time != null
                && !LocalDateTime.of(date, time).isBefore(now.truncatedTo(ChronoUnit.MINUTES));
        if (selectedForecastUpcoming && (numeric(weather.getPop()) && Double.parseDouble(weather.getPop()) >= 60
                || precipitationKnown(weather.getPty()) && !"0".equals(weather.getPty()))) {
            return time.getHour() + "시 " + (precipitationKnown(weather.getPty()) && !"0".equals(weather.getPty())
                    ? WeatherCondition.precipitation(weather.getPty()) + " 예보가 있어요." : "강수 가능성이 높아요.");
        }
        List<TimedHour> readings = upcoming.stream().limit(6)
                .filter(point -> point.source().temperature() != null).toList();
        if (!readings.isEmpty()) {
            var temps = readings.stream().mapToInt(point -> point.source().temperature()).summaryStatistics();
            LocalTime first = readings.get(0).time();
            LocalTime last = readings.get(readings.size() - 1).time();
            String period = first.equals(last) ? first.toString() : first + "~" + last;
            if (first.until(last, java.time.temporal.ChronoUnit.MINUTES) != (readings.size() - 1) * 60L) {
                period += " 중 확인된 " + readings.size() + "개 시각";
            }
            String range = temps.getMin() == temps.getMax() ? temps.getMin() + "°C"
                    : temps.getMin() + "°C~" + temps.getMax() + "°C";
            return period + " 기온은 " + range + "로 예상돼요.";
        }
        if (date != null && time != null && !selectedForecastUpcoming) return "지난 시각의 예보예요. 최신 날씨를 확인해 주세요.";
        if (!numeric(weather.getTmp()) || !numeric(weather.getPop())) return "일부 날씨 자료를 확인하고 있어요.";
        return "선택한 시각의 예보를 모아 전해드려요.";
    }

    private static String relativeDay(LocalDate date, LocalDate today) {
        if (date == null) return null;
        return switch ((int) ChronoUnit.DAYS.between(today, date)) {
            case 0 -> "오늘";
            case 1 -> "내일";
            case 2 -> "모레";
            default -> null;
        };
    }

    private static String precipitationSummary(WeatherDto weather, List<TimedHour> upcoming) {
        Integer max = upcoming.stream().map(point -> point.source().precipitationProbability())
                .filter(Objects::nonNull).max(Integer::compareTo).orElse(null);
        TimedHour first = upcoming.stream().filter(hour -> rainRisk(hour.source())).findFirst().orElse(null);
        String firstText = first == null ? "" : first.time() + " " + rainLabel(first.source());
        if (max != null) return firstText + (first == null ? "" : " · ") + "확인한 시각 강수확률 최대 " + max + "%";
        if (first != null) return firstText + " · 확률 자료 없음";
        return numeric(weather.getPop()) ? metric(weather.getPop(), "%") + " · 선택 시각 기준" : MISSING;
    }

    private static String packing(WeatherDto weather, List<TimedHour> upcoming, LocalDate date, boolean elapsed) {
        if (elapsed) {
            if (upcoming.isEmpty()) return "";
            weather = forPacking(weather, date, upcoming.get(0));
        }
        var items = new LinkedHashSet<String>();
        boolean coldWarning = weather.getWeatherWarningTitle().contains("한파");
        if (weather.hasTemperatureData() || coldWarning) items.add(weather.getOuterAdvice());
        boolean snow = upcoming.stream().anyMatch(h -> h.source().precipitation() != null
                && h.source().precipitation().contains("눈"));
        if (snow) items.add("미끄럼 방지 방수화");
        else if (weather.isRainRisk() || weather.isWindRisk() || weather.hasCoreWeatherData()) {
            items.add(weather.getFootwearAdvice());
        }
        for (String item : weather.getEssentials().split(" · ")) {
            if (!List.of("미끄럼 방지 신발", "시간별 예보 확인", "자료 확인 필요").contains(item)) items.add(item);
        }
        List<TimedHour> wet = upcoming.stream().filter(hour -> rainRisk(hour.source())).toList();
        if (wet.stream().anyMatch(hour -> hour.source().windSpeed() != null && hour.source().windSpeed() >= 8)) {
            items.remove("우산");
            items.add("방수 겉옷");
        } else if (!wet.isEmpty() && !items.contains("방수 겉옷")) {
            items.add("우산");
        }
        if (items.isEmpty()) return "";
        String basis = elapsed ? upcoming.get(0).time() + "부터 · " : "";
        return basis + String.join(" · ", items);
    }

    // Replacing a past hour must clear even the values missing in its successor.
    // Carry only the user's preferences and data that do not belong to the past hour.
    private static WeatherDto forPacking(WeatherDto weather, LocalDate date, TimedHour next) {
        var hour = next.source();
        var start = date.atTime(next.time());
        var warnings = weather.getWarningReport();
        return weather.toBuilder().time(next.time().format(DateTimeFormatter.ofPattern("HHmm")))
                .tmp(Objects.toString(hour.temperature(), null)).pop(Objects.toString(hour.precipitationProbability(), null))
                .sky(WeatherCondition.skyCode(hour.sky())).pty(WeatherCondition.precipitationCode(hour.precipitation()))
                .reh(Objects.toString(hour.humidity(), null)).wsd(Objects.toString(hour.windSpeed(), null))
                .weatherWarningTitle(warnings == null ? null : warnings.titlesAt(start, start.plusHours(1))).build();
    }

    private static String airQuality(WeatherDto weather) {
        if ("UNAVAILABLE".equals(weather.getAirQualityStatus())) return "측정 자료 조회 실패";
        if ("DELAYED".equals(weather.getAirQualityStatus())) return "이전 관측 · 측정 지연";
        if ("UNKNOWN_TIME".equals(weather.getAirQualityStatus())) return "측정 시각 미확인";
        if ("OBSERVATION_ONLY".equals(weather.getAirQualityStatus())) return "최근 관측만 제공 · 해당 날짜 예보 없음";
        if ((numeric(weather.getPm10Value()) || numeric(weather.getPm25Value()))
                && MISSING.equals(sourceTime(weather.getAirQualityObservedAt()))) return "측정 시각 미확인";
        String pm10 = grade(weather.getPm10Grade());
        String pm25 = grade(weather.getPm25Grade());
        String reference = "REGIONAL_REFERENCE".equals(weather.getAirQualityStationBasis())
                ? "시·도 참고 관측 · " : "";
        return reference + "미세 " + pm10 + " · 초미세 " + pm25;
    }

    private static String grade(String value) {
        if (value == null) return MISSING;
        return switch (value) { case "1" -> "좋음"; case "2" -> "보통"; case "3" -> "나쁨"; case "4" -> "매우 나쁨"; default -> MISSING; };
    }

    private static boolean rainRisk(HourlyWeatherDto.Hour hour) {
        return hour.precipitationProbability() != null && hour.precipitationProbability() >= 60
                || present(hour.precipitation()) && !List.of("없음", "강수 없음", MISSING, "알 수 없음").contains(hour.precipitation());
    }

    private static String rainLabel(HourlyWeatherDto.Hour hour) {
        return present(hour.precipitation()) && !List.of("없음", "강수 없음", MISSING, "알 수 없음").contains(hour.precipitation())
                ? hour.precipitation() + " 예보" : "강수 가능성";
    }

    private static boolean precipitationKnown(String value) { return value != null && List.of("0", "1", "2", "3", "4").contains(value); }
    private static boolean present(String value) { return value != null && !value.isBlank() && !"-".equals(value) && !"null".equalsIgnoreCase(value); }
    private static boolean numeric(String value) { return present(value) && value.matches("-?\\d+(?:\\.\\d+)?"); }
    private static String metric(String value, String unit) { return numeric(value) ? value.replaceFirst("\\.0$", "") + unit : MISSING; }
    private static String number(Number value, String unit) { return value == null ? MISSING : value + unit; }

    private static LocalDate parseDate(String value) {
        try { return LocalDate.parse(value, value != null && value.length() == 8 ? DateTimeFormatter.BASIC_ISO_DATE : DateTimeFormatter.ISO_LOCAL_DATE); }
        catch (Exception ignored) { return null; }
    }

    private static LocalTime parseTime(String value) {
        try { return LocalTime.parse(value, value != null && value.length() == 4 ? DateTimeFormatter.ofPattern("HHmm").withResolverStyle(java.time.format.ResolverStyle.STRICT) : DateTimeFormatter.ISO_LOCAL_TIME); }
        catch (Exception ignored) { return null; }
    }

    private static boolean differentIssues(String issuedAt, String hourlyIssuedAt) {
        if (!present(issuedAt) && !present(hourlyIssuedAt)) return false;
        if (!present(issuedAt) || !present(hourlyIssuedAt)) return true;
        try {
            return !OffsetDateTime.parse(issuedAt).isEqual(OffsetDateTime.parse(hourlyIssuedAt));
        } catch (java.time.format.DateTimeParseException invalid) {
            return true;
        }
    }

    private static String sourceTime(String value) {
        try { return Instant.parse(value).atZone(KOREA_ZONE).format(SOURCE_TIME) + " KST"; }
        catch (Exception ignored) { }
        try { return OffsetDateTime.parse(value).atZoneSameInstant(KOREA_ZONE).format(SOURCE_TIME) + " KST"; }
        catch (Exception ignored) { return MISSING; }
    }
}
