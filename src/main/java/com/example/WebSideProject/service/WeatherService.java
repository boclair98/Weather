package com.example.WebSideProject.service;

import com.example.WebSideProject.Enum.WeatherPeriod;
import com.example.WebSideProject.Enum.ActivityType;
import com.example.WebSideProject.Enum.TemperatureSensitivity;
import com.example.WebSideProject.dto.DailyWeatherDto;
import com.example.WebSideProject.dto.WeatherMailBriefingDto;
import com.example.WebSideProject.entity.User;
import com.example.WebSideProject.dto.SafetyInsightDto;
import com.example.WebSideProject.dto.WeatherDto;
import com.example.WebSideProject.dto.WeatherCondition;
import com.example.WebSideProject.dto.WarningReport;
import com.example.WebSideProject.dto.ForecastProvenanceDto;
import com.example.WebSideProject.dto.WeatherDecisionDto;
import com.example.WebSideProject.dto.HourlyWeatherDto;
import com.example.WebSideProject.dto.CurrentWeatherDto;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class WeatherService {

    private static final String KMA_SOURCE_NAME = "기상청 단기예보";
    private static final Set<String> CORE_FIELDS = Set.of("TMP", "POP", "PTY", "REH", "WSD", "SKY");
    private static final String KMA_SOURCE_URL = "https://www.weather.go.kr/w/weather/forecast/short-term.do";
    private static final Duration FALLBACK_MAX_AGE = Duration.ofHours(2);
    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter KMA_TIMESTAMP = DateTimeFormatter.ofPattern("uuuuMMddHHmm")
            .withResolverStyle(java.time.format.ResolverStyle.STRICT);

    @Value("${weather.api.key}")
    private String apiKey;

    @Value("${weather.api.base-url}")
    private String baseUrl;

    @Value("${air-quality.api.key:}")
    private String airQualityApiKey;

    @Value("${air-quality.api.base-url:https://apis.data.go.kr/B552584/ArpltnInforInqireSvc}")
    private String airQualityBaseUrl;

    private final RestTemplate restTemplate;
    private final WeatherSafetyService weatherSafetyService;
    private final ExternalApiGuard externalApiGuard;
    private final ProviderReads reads;
    private Clock clock = Clock.systemUTC();
    private final ConcurrentRead<String, ForecastPayload> issueReads = new ConcurrentRead<>();
    private final Cache<String, ForecastPayload> issues = Caffeine.newBuilder()
            .maximumSize(256).expireAfterWrite(Duration.ofMinutes(10)).build();
    // A later issue may omit one or both daily extremes. Store those fields separately
    // so reading a past issue can never overwrite the current hourly fallback.
    private final Cache<String, PublishedRange> morningRanges = Caffeine.newBuilder()
            .maximumSize(2048).expireAfterWrite(Duration.ofDays(1)).build();
    private final Cache<String, List<AirQualityInfo.Reading>> airReadings = Caffeine.newBuilder()
            .maximumSize(24).expireAfterWrite(Duration.ofMinutes(5)).build();
    private final Cache<String, ForecastPayload> latestForecastSnapshots = Caffeine.newBuilder()
            .maximumSize(512)
            .expireAfterWrite(FALLBACK_MAX_AGE)
            .build();
    private final Cache<String, CurrentWeatherDto> latestObservationSnapshots = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(FALLBACK_MAX_AGE)
            .build();

    private final ConcurrentRead<String, CurrentWeatherDto> observationReads = new ConcurrentRead<>();
    private final Cache<String, CurrentWeatherDto> observations = Caffeine.newBuilder()
            .maximumSize(4096).expireAfterWrite(Duration.ofMinutes(10)).build();

    public CurrentWeatherDto getCurrentWeather(int nx, int ny, String locationName) {
        validateGrid(nx, ny);
        LocalDateTime now = koreanNow();
        LocalDateTime availableObservation = now.minusMinutes(10).truncatedTo(java.time.temporal.ChronoUnit.HOURS);
        String snapshotKey = "current:" + nx + ":" + ny + ":" + (locationName == null ? "" : locationName);
        try {
            return rememberObservation(snapshotKey, observationAt(snapshotKey, nx, ny, locationName, availableObservation));
        } catch (RuntimeException e) {
            CurrentWeatherDto snapshot = latestObservationSnapshots.getIfPresent(snapshotKey);
            // A published issue can reach the portal late. Only an explicit
            // no-data response warrants another query, never an outage or quota error.
            LocalDateTime previousHour = availableObservation.minusHours(1);
            if ((e instanceof AwaitingObservation || e.getCause() instanceof AwaitingObservation)
                    && (snapshot == null || java.time.OffsetDateTime.parse(snapshot.observedAt()).toLocalDateTime().isBefore(previousHour))) {
                try {
                    snapshot = rememberObservation(snapshotKey, observationAt(snapshotKey, nx, ny, locationName, previousHour));
                } catch (RuntimeException previousUnavailable) {
                    log.warn("직전 정시 실황을 확인하지 못했습니다.");
                }
            }
            if (snapshot != null && !java.time.OffsetDateTime.parse(snapshot.fetchedAt()).toInstant()
                    .isBefore(clock.instant().minus(FALLBACK_MAX_AGE))) {
                log.warn("기상청 실황 장애로 마지막 정상 실황 사용: nx={}, ny={}", nx, ny);
                return snapshot.asFallback();
            }
            log.warn("기상청 초단기실황을 확인하지 못했습니다.");
            throw new IllegalStateException("현재 관측을 가져오지 못했습니다. 시간별 예보는 계속 확인할 수 있습니다.", e);
        }
    }

    private CurrentWeatherDto rememberObservation(String key, CurrentWeatherDto observation) {
        return latestObservationSnapshots.asMap().compute(key, (ignored, previous) -> previous != null
                && previous.observedAt().compareTo(observation.observedAt()) > 0 ? previous : observation);
    }

    private CurrentWeatherDto observationAt(String key, int nx, int ny, String location, LocalDateTime at) {
        String issue = key + ":" + at;
        return observationReads.share(issue, () -> observations.get(issue, ignored -> requestCurrentWeather(
                nx, ny, location, at.format(DateTimeFormatter.BASIC_ISO_DATE), at.format(DateTimeFormatter.ofPattern("HHmm")))));
    }

    private static final class AwaitingObservation extends IllegalStateException {
        AwaitingObservation() { super("이번 정시 관측이 아직 제공되지 않았습니다."); }
    }

    private CurrentWeatherDto requestCurrentWeather(
            int nx, int ny, String locationName, String baseDate, String baseTime
    ) {
        String encodedApiKey = normalizePublicDataServiceKey(apiKey);
        URI uri = UriComponentsBuilder.fromUriString(baseUrl + "/getUltraSrtNcst")
                .queryParam("serviceKey", encodedApiKey)
                .queryParam("pageNo", 1)
                .queryParam("numOfRows", 100)
                .queryParam("dataType", "JSON")
                .queryParam("base_date", baseDate)
                .queryParam("base_time", baseTime)
                .queryParam("nx", nx)
                .queryParam("ny", ny)
                .build(true)
                .toUri();

        String response = externalApiGuard.execute("kma-nowcast", () -> restTemplate.getForObject(uri, String.class));
        return parseCurrentWeather(response, locationName, new ObservationKey(nx, ny, baseDate, baseTime));
    }

    CurrentWeatherDto parseCurrentWeather(String response, String locationName) {
        return parseCurrentWeather(response, locationName, null);
    }

    private record ObservationKey(int nx, int ny, String date, String time) {}

    private CurrentWeatherDto parseCurrentWeather(String response, String locationName, ObservationKey expected) {
        JSONArray items = validateForecastResponse(response, true);
        Map<String, Map<String, String>> groups = new HashMap<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.getJSONObject(i);
            String time = item.optString("baseDate") + item.optString("baseTime");
            if (expected != null && !matchesSource(item, expected.nx(), expected.ny(), expected.date(), expected.time())) continue;
            if (!isValidTimestamp(time)) continue;
            addField(groups.computeIfAbsent(time, key -> new HashMap<>()),
                    item.optString("category"), item.optString("obsrValue"));
        }
        String observed = groups.keySet().stream().filter(key -> groups.get(key).containsKey("T1H"))
                .max(String::compareTo).orElseThrow(() -> new IllegalStateException("기상청 실황에 해당 시각 필수 관측값이 없습니다."));
        String observedAt = LocalDateTime.parse(observed, KMA_TIMESTAMP).atZone(KOREA_ZONE).toOffsetDateTime().toString();
        Map<String, String> values = groups.get(observed);
        if (!values.containsKey("T1H") || !values.containsKey("REH") || !values.containsKey("WSD")) {
            throw new IllegalStateException("기상청 실황 응답에 필수 관측값이 없습니다.");
        }
        double temperature = requireDouble(values.get("T1H"), "기온");
        int humidity = requireInt(values.get("REH"), "습도");
        double windSpeed = requireDouble(values.get("WSD"), "풍속");
        if (temperature < -100 || temperature > 100 || humidity < 0 || humidity > 100 || windSpeed < 0 || windSpeed >= 900) {
            throw new IllegalStateException("기상청 실황 관측값이 유효 범위를 벗어났습니다.");
        }
        return CurrentWeatherDto.of(
                locationName,
                observedAt,
                temperature, humidity, windSpeed,
                rainAmount(values.get("RN1")),
                currentPrecipitationLabel(values.getOrDefault("PTY", "")), clock
        );
    }

    private static boolean isValidTimestamp(String timestamp) {
        if (timestamp.length() != 12) return false;
        try {
            LocalDateTime.parse(timestamp, KMA_TIMESTAMP);
            return true;
        } catch (java.time.DateTimeException e) {
            return false;
        }
    }

    private String rainAmount(String value) {
        String amount = normalizeNonNegativeMeasurement(value);
        return "-".equals(amount) || Double.parseDouble(amount) >= 900 ? "-" : amount;
    }

    private String currentPrecipitationLabel(String value) {
        return switch (value) {
            case "0" -> "없음";
            case "1" -> "비";
            case "2" -> "비 또는 눈";
            case "3" -> "눈";
            case "4" -> "소나기";
            case "5" -> "빗방울";
            case "6" -> "빗방울·눈날림";
            case "7" -> "눈날림";
            default -> "정보 없음";
        };
    }

    private int requireInt(String value, String fieldName) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            throw new IllegalStateException("기상청 실황 " + fieldName + " 값이 올바르지 않습니다.", e);
        }
    }

    private double requireDouble(String value, String fieldName) {
        try {
            double parsed = Double.parseDouble(value);
            if (!Double.isFinite(parsed)) throw new NumberFormatException("Non-finite observation");
            return parsed;
        } catch (Exception e) {
            throw new IllegalStateException("기상청 실황 " + fieldName + " 값이 올바르지 않습니다.", e);
        }
    }

    public WarningReport getWarnings(String locationName) {
        return weatherSafetyService.getWarnings(locationName);
    }

    public WeatherDto getWeather(int nx, int ny) {
        return getWeather(nx, ny, WeatherPeriod.MORNING);
    }

    public WeatherDto getWeather(int nx, int ny, WeatherPeriod period) {
        return getWeather(nx, ny, period, null);
    }

    public WeatherDto getWeather(int nx, int ny, WeatherPeriod period, String locationName) {
        validateGrid(nx, ny);
        LocalDateTime requestedAt = koreanNow();
        ForecastBase forecastBase = getForecastBase(requestedAt);
        String targetDate = requestedAt.toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE);
        return getWeather(nx, ny, period, locationName, forecastBase.date(), forecastBase.time(), targetDate);
    }

    /** The decision, mail body and history must describe the same forecast read. */
    public record MailEdition(WeatherDto forecast, HourlyWeatherDto hourly) {}

    public MailEdition getDeliveryWeather(User user, WeatherPeriod period) {
        String name = user.getLocationName();
        MailForecast selection = mailForecast(user.getNx(), user.getNy(), name, 0, period);
        WeatherDto point = selection.forecast().toBuilder()
                .periodLabel(period == null ? "첫 브리핑" : period.getLabel()).build();
        return new MailEdition(point, mailHours(selection.source(), name, selection.date()));
    }

    public record AlertWindow(List<WeatherDto> points, String warnings, HourlyWeatherDto hourly) {}

    private HourlyWeatherDto mailHours(ForecastPayload payload, String name, LocalDate date) {
        if (payload == null) return null;
        try {
            return hourlyFor(payload, name, date);
        } catch (IllegalStateException unavailable) {
            // In particular, the last issuance can lack hours for this date.
            // An independently confirmed warning is still useful by itself.
            return null;
        }
    }

    /** Scheduled checks run at :15 from 07:15 through 21:15 KST. Inspect each intervening
     * forecast hour and the entire warning interval, independent of the regular letter's period. */
    public AlertWindow getAlertWindow(User user, WeatherPeriod period) {
        int nx = user.getNx();
        int ny = user.getNy();
        validateGrid(nx, ny);
        String name = user.getLocationName();
        LocalDateTime start = koreanNow();
        LocalDateTime end = start.plusHours(2);
        LocalDate date = start.toLocalDate();
        ForecastBase base = getForecastBase(start);
        var air = readAir(name);
        SafetyInsightDto safety = weatherSafetyService.getSafetyInsight(name, 0);
        String warnings = safety.warnings() == null
                ? safety.weatherWarningTitle() : safety.warnings().titlesAt(start, end);
        List<WeatherDto> upcoming = new ArrayList<>();
        ForecastPayload payload;
        try {
            payload = requestForecast(nx, ny, base.date(), base.time(), date.format(DateTimeFormatter.BASIC_ISO_DATE));
        } catch (IllegalStateException unavailable) {
            // A forecast outage must not discard a confirmed KMA warning or an air reading.
            payload = null;
        }
        if (payload != null) {
            var range = displayRange(nx, ny, payload, date, start).join();
            for (var point : parseHourlyForecasts(payload, date)) {
                if (point.time().isBefore(start) || !point.time().isBefore(end)) continue;
                WeatherDto raw = pointWeather(point, payload, range, period.getLabel());
                upcoming.add(context(raw, safety, air.join(), point.time(), point.time().plusHours(1)));
            }
        }
        if (upcoming.isEmpty()) {
            WeatherDto unavailable = WeatherDto.builder().date(date.format(DateTimeFormatter.BASIC_ISO_DATE))
                    .periodLabel(period.getLabel()).dataSourceName(KMA_SOURCE_NAME).dataSourceUrl(KMA_SOURCE_URL).build();
            upcoming.add(context(unavailable, safety, air.join(), start, end));
        }
        return new AlertWindow(List.copyOf(upcoming), warnings, mailHours(payload, name, date));
    }

    public WeatherMailBriefingDto previewMail(
            int nx, int ny, String name, int dayOffset, TemperatureSensitivity sensitivity, ActivityType activity) {
        MailForecast selection = mailForecast(nx, ny, name, dayOffset, null);
        WeatherDto styled = selection.forecast().toBuilder().temperatureSensitivity(sensitivity)
                .activityType(activity).build();
        return WeatherMailBriefingDto.from(styled,
                hourlyFor(selection.source(), name, selection.date()), selection.asOf());
    }

    private record MailForecast(WeatherDto forecast, ForecastPayload source, LocalDate date, Clock asOf) {}

    /** The welcome mail and its preview use the same issue, minute and missing-hour rules. */
    private MailForecast mailForecast(int nx, int ny, String name, int dayOffset, WeatherPeriod period) {
        validateGrid(nx, ny);
        if (dayOffset < 0 || dayOffset > 2) throw new IllegalArgumentException("오늘부터 모레까지 선택해주세요.");
        LocalDateTime now = koreanNow();
        ForecastBase base = getForecastBase(now);
        LocalDateTime earliest = now.withSecond(0).withNano(0);
        if (period != null && now.getHour() < period.getTargetHour()) {
            earliest = now.toLocalDate().atTime(period.getTargetHour(), 0);
        }
        // Once today's last whole hour has passed, a new letter starts tomorrow.
        // Missing measurements before then must never silently change the day.
        int day = dayOffset == 0 && earliest.toLocalTime().isAfter(java.time.LocalTime.of(23, 0)) ? 1 : dayOffset;
        LocalDate date = now.toLocalDate().plusDays(day);
        ForecastPayload payload = requestForecast(nx, ny, base.date(), base.time(), date.format(DateTimeFormatter.BASIC_ISO_DATE));
        for (HourlyForecast point : parseHourlyForecasts(payload, date)) {
            if (point.time().isBefore(earliest)) continue;
            var range = displayRange(nx, ny, payload, date, now);
            WeatherDto raw = pointWeather(point, payload, range.join(), "시간별");
            if (!raw.hasTemperatureData() && !raw.hasPrecipitationData()) continue;
            var air = readAir(name);
            WeatherDto forecast = context(raw, weatherSafetyService.getSafetyInsight(name, day),
                    air.join(), point.time(), point.time().plusHours(1));
            return new MailForecast(forecast, payload, date, Clock.fixed(now.atZone(KOREA_ZONE).toInstant(), KOREA_ZONE));
        }
        throw new IllegalStateException("선택한 날의 남은 예보가 없어요. 다른 날짜를 선택해주세요.");
    }

    public WeatherDto getWeatherAt(int nx, int ny, String locationName, LocalDateTime arrival) {
        validateGrid(nx, ny);
        LocalDateTime requestedAt = koreanNow();
        LocalDate date = parseDecisionDate(arrival.toLocalDate().toString(), requestedAt.toLocalDate());
        LocalDateTime hour = arrival.withMinute(0).withSecond(0).withNano(0);
        ForecastBase base = getForecastBase(requestedAt);
        String key = date.format(DateTimeFormatter.BASIC_ISO_DATE);
        ForecastPayload payload = requestForecast(nx, ny, base.date(), base.time(), key);
        WeatherDto point = forecastPoint(payload, parseHourlyForecasts(payload, date),
                payloadRange(payload, key), hour, "이동");
        int offset = (int) java.time.temporal.ChronoUnit.DAYS.between(requestedAt.toLocalDate(), date);
        var air = readAir(locationName);
        return context(point, weatherSafetyService.getSafetyInsight(locationName, offset),
                air.join(), arrival, arrival.plusSeconds(1));
    }

    public DailyWeatherDto getDailyWeather(int nx, int ny, String locationName) {
        return getDailyWeather(nx, ny, locationName, 0);
    }

    public DailyWeatherDto getDailyWeather(int nx, int ny, String locationName, int dayOffset) {
        validateGrid(nx, ny);
        if (dayOffset < 0 || dayOffset > 2) {
            throw new IllegalArgumentException("dayOffset은 0부터 2까지만 지원합니다.");
        }
        LocalDateTime requestedAt = koreanNow();
        ForecastBase base = getForecastBase(requestedAt);
        String date = requestedAt.toLocalDate().plusDays(dayOffset).format(DateTimeFormatter.BASIC_ISO_DATE);
        var air = readAir(locationName);
        // The 23:00 issue can start at midnight tomorrow. Preserve today's
        // observations, warning and published extremes even without any hours left.
        boolean dayEnded = base.date().equals(date) && "2300".equals(base.time());
        ForecastPayload payload = requestForecast(nx, ny, base.date(), base.time(), dayEnded ? null : date);
        var range = displayRange(nx, ny, payload, requestedAt.toLocalDate().plusDays(dayOffset), requestedAt);
        return dailyFor(payload, locationName, requestedAt, dayOffset, air, range);
    }

    public List<DailyWeatherDto> getPlannerDailyWeatherList(int nx, int ny, String locationName) {
        validateGrid(nx, ny);
        LocalDateTime requestedAt = koreanNow();
        ForecastBase forecastBase = getForecastBase(requestedAt);
        var air = readAir(locationName);
        ForecastPayload payload = requestForecast(nx, ny, forecastBase.date(), forecastBase.time(), null);
        List<DailyWeatherDto> days = new ArrayList<>();
        for (int day = 0; day < 3; day++) {
            String date = requestedAt.toLocalDate().plusDays(day).format(DateTimeFormatter.BASIC_ISO_DATE);
            // The planner explicitly compares its three representative temperatures only.
            days.add(dailyFor(payload, locationName, requestedAt, day, air,
                    CompletableFuture.completedFuture(payloadRange(payload, date))));
        }
        return List.copyOf(days);
    }

    public HourlyWeatherDto getHourlyWeather(int nx, int ny, String locationName, int dayOffset) {
        validateGrid(nx, ny);
        if (dayOffset < 0 || dayOffset > 2) {
            throw new IllegalArgumentException("dayOffset은 0부터 2까지만 지원합니다.");
        }
        LocalDateTime now = koreanNow();
        LocalDate targetDate = now.toLocalDate().plusDays(dayOffset);
        ForecastBase forecastBase = getForecastBase(now);
        String date = targetDate.format(DateTimeFormatter.BASIC_ISO_DATE);
        boolean dayEnded = forecastBase.date().equals(date) && "2300".equals(forecastBase.time());
        ForecastPayload payload = requestForecast(nx, ny, forecastBase.date(), forecastBase.time(), dayEnded ? null : date);
        return hourlyFor(payload, locationName, targetDate);
    }

    private HourlyWeatherDto hourlyFor(ForecastPayload payload, String locationName, LocalDate targetDate) {
        List<HourlyForecast> forecasts = parseHourlyForecasts(payload, targetDate);
        if (forecasts.isEmpty()) {
            LocalDateTime issue = java.time.OffsetDateTime.parse(payload.forecastIssuedAt()).toLocalDateTime();
            if (targetDate.equals(issue.toLocalDate()) && issue.getHour() == 23) {
                return new HourlyWeatherDto(locationName, targetDate.toString(),
                        "오늘 남은 정시 예보 없음", "강수 시각 자료 없음", null, null, null, List.of(),
                        hourlyProvenance(payload, forecasts));
            }
            throw new IllegalStateException("선택한 날짜의 시간별 예보가 없습니다.");
        }

        Integer minimum = forecasts.stream().map(HourlyForecast::temperature).filter(Objects::nonNull)
                .min(Integer::compareTo).orElse(null);
        Integer maximum = forecasts.stream().map(HourlyForecast::temperature).filter(Objects::nonNull)
                .max(Integer::compareTo).orElse(null);
        Integer maximumPop = forecasts.stream().map(HourlyForecast::pop).filter(Objects::nonNull)
                .max(Integer::compareTo).orElse(null);
        List<HourlyForecast> rainHours = forecasts.stream().filter(this::hasPrecipitationRisk).toList();
        String precipitationSummary = buildHourlyPrecipitationSummary(forecasts, rainHours);
        String headline = (minimum == null ? "기온 자료 없음" : minimum + "°C ~ " + maximum + "°C")
                + " · " + precipitationSummary;

        List<HourlyWeatherDto.Hour> hours = forecasts.stream()
                .map(forecast -> new HourlyWeatherDto.Hour(
                        forecast.time().toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                        forecast.temperature(),
                        forecast.pop(),
                        WeatherCondition.precipitation(forecast.pty()),
                        forecast.humidity(),
                        forecast.wind() == null ? null : Math.round(forecast.wind() * 10.0) / 10.0,
                        WeatherCondition.sky(forecast.sky())
                ))
                .toList();

        return new HourlyWeatherDto(
                locationName == null || locationName.isBlank() ? "선택 위치" : locationName,
                targetDate.toString(),
                headline,
                precipitationSummary,
                minimum,
                maximum,
                maximumPop,
                hours,
                hourlyProvenance(payload, forecasts)
        );
    }

    public WeatherDecisionDto getDecisionWindow(
            int nx,
            int ny,
            String locationName,
            String targetDate,
            String targetTime,
            int flexMinutes,
            int durationMinutes
    ) {
        return getDecisionWindow(nx, ny, locationName, targetDate, targetTime, flexMinutes, durationMinutes,
                TemperatureSensitivity.NONE, ActivityType.DAILY);
    }

    public WeatherDecisionDto getDecisionWindow(int nx, int ny, String locationName, String targetDate,
            String targetTime, int flexMinutes, int durationMinutes,
            TemperatureSensitivity sensitivity, ActivityType activity) {
        validateGrid(nx, ny);
        LocalDateTime requestedAt = koreanNow();
        LocalDate date = parseDecisionDate(targetDate, requestedAt.toLocalDate());
        LocalTime requestedTime = parseDecisionTime(targetTime);
        if (flexMinutes < 0 || flexMinutes > 180) {
            throw new IllegalArgumentException("조정 가능 시간은 0분부터 180분까지 지원합니다.");
        }
        if (durationMinutes < 30 || durationMinutes > 180 || durationMinutes % 30 != 0) {
            throw new IllegalArgumentException("외출 시간은 30분 단위로 30분부터 180분까지 지원합니다.");
        }

        ForecastBase forecastBase = getForecastBase(requestedAt);
        ForecastPayload payload = requestForecast(
                nx, ny, forecastBase.date(), forecastBase.time(), date.format(DateTimeFormatter.BASIC_ISO_DATE)
        );
        List<HourlyForecast> hourly = new ArrayList<>(parseHourlyForecasts(payload, date));
        if (hourly.isEmpty()) {
            throw new IllegalStateException("선택한 시간에 사용할 수 있는 시간별 예보가 없습니다.");
        }

        LocalDateTime requested = LocalDateTime.of(date, requestedTime);
        int offset = (int) java.time.temporal.ChronoUnit.DAYS.between(requestedAt.toLocalDate(), date);
        Map<LocalDate, SafetyInsightDto> safetyByDate = new HashMap<>();
        safetyByDate.put(date, weatherSafetyService.getSafetyInsight(locationName, offset));
        LocalDateTime midnight = date.plusDays(1).atStartOfDay();
        if (offset < 2 && requested.plusMinutes((long) flexMinutes + durationMinutes).isAfter(midnight)) {
            LocalDateTime until = requested.plusMinutes((long) flexMinutes + durationMinutes);
            hourly.addAll(parseHourlyForecasts(payload, date.plusDays(1)).stream()
                    .filter(point -> point.time().isBefore(until)).toList());
            safetyByDate.put(date.plusDays(1), weatherSafetyService.getSafetyInsight(locationName, offset + 1));
        }
        AirQualityInfo air = safelyGetAirQuality(locationName);
        var starts = decisionStarts(requestedAt, requested, flexMinutes);
        List<DecisionCandidate> candidates = buildDecisionCandidates(hourly, requested, starts, durationMinutes,
                payload, safetyByDate, air, sensitivity, activity);
        DecisionCandidate baseline = candidates.stream().filter(c -> c.shiftMinutes() == 0).findFirst().orElse(null);
        DecisionCandidate recommended = candidates.stream().filter(c -> c.holdReason().isEmpty())
                .min(Comparator.comparingInt(DecisionCandidate::score).reversed()
                        .thenComparingLong(candidate -> Math.abs(candidate.shiftMinutes()))
                        .thenComparingInt(DecisionCandidate::maxPop)
                        .thenComparingDouble(DecisionCandidate::maxWind)
                        .thenComparing(DecisionCandidate::start))
                .orElse(null);
        int improvement = baseline == null || recommended == null ? 0 : recommended.score() - baseline.score();
        List<String> checklist = recommended == null ? List.of("출발 전 최신 예보와 기상특보를 확인하세요.") : recommended.packing();
        String headline = recommended == null ? "추천할 수 있는 출발 시간이 없어요."
                : recommended.start().toLocalTime() + " 출발을 추천해요.";
        String rationale = recommended == null
                ? candidates.stream().map(DecisionCandidate::holdReason).distinct().limit(3)
                        .reduce((a, b) -> a + " · " + b).orElse("지난 시간 또는 연속된 예보 부족 · 다른 시각을 선택하세요.")
                : buildDecisionRationale(baseline, recommended);

        List<WeatherDecisionDto.WindowCandidate> responseCandidates = candidates.stream()
                .sorted(Comparator.comparing(DecisionCandidate::start))
                .map(candidate -> new WeatherDecisionDto.WindowCandidate(
                        candidate.start().toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                        candidate.end().toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                        candidate.score(),
                        candidate.holdReason().isEmpty() ? candidate.worst().getOutingScoreLabel() : "추천 보류",
                        candidate.maxPop(),
                        WeatherCondition.precipitation(candidate.pty()),
                        candidate.temperature(),
                        Math.round(candidate.maxWind() * 10.0) / 10.0,
                        candidate == recommended, candidate.condition(), candidate.holdReason(),
                        candidate.apparentTemperature(), candidate.scoreBasis(), candidate.warnings()
                ))
                .toList();

        return new WeatherDecisionDto(
                locationName == null || locationName.isBlank() ? "선택 위치" : locationName,
                date.toString(),
                requestedTime.format(DateTimeFormatter.ofPattern("HH:mm")),
                recommended == null ? null : recommended.start().toLocalTime().toString(),
                recommended == null ? null : recommended.end().toLocalTime().toString(),
                durationMinutes,
                recommended == null ? 0 : (int) recommended.shiftMinutes(),
                baseline == null ? -1 : baseline.score(),
                recommended == null ? -1 : recommended.score(),
                improvement,
                headline,
                rationale,
                checklist,
                responseCandidates,
                decisionProvenance(payload, hourly, starts, durationMinutes)
        );
    }

    private DailyWeatherDto dailyFor(ForecastPayload payload, String locationName, LocalDateTime requestedAt, int dayOffset,
                                     CompletableFuture<AirQualityInfo> airRead, CompletableFuture<DailyRange> rangeRead) {
        LocalDate date = requestedAt.toLocalDate().plusDays(dayOffset);
        String target = date.format(DateTimeFormatter.BASIC_ISO_DATE);
        String label = List.of("오늘", "내일", "모레").get(dayOffset);
        SafetyInsightDto safety = weatherSafetyService.getSafetyInsight(locationName, dayOffset);
        AirQualityInfo air = airRead.join();
        List<HourlyForecast> points = parseHourlyForecasts(payload, date);
        DailyRange range = rangeRead.join();
        List<WeatherDto> periods = new ArrayList<>();
        for (WeatherPeriod period : WeatherPeriod.values()) {
            LocalDateTime at = date.atTime(period.getTargetHour(), 0);
            WeatherDto weather = forecastPoint(payload, points, range, at, period.getLabel());
            periods.add(context(weather, safety, air, at, at.plusHours(1)));
        }
        DailyWeatherDto result = DailyWeatherDto.from(periods.get(0), periods.get(1), periods.get(2), label, target,
                Clock.fixed(requestedAt.atZone(KOREA_ZONE).toInstant(), KOREA_ZONE));
        List<WeatherDto> hours = points.stream().map(point -> context(
                pointWeather(point, payload, range, "시간별"), safety, air, point.time(), point.time().plusHours(1)
        )).toList();
        return result.withHours(hours);
    }

    public WeatherDto getWeatherForBase(
            int nx,
            int ny,
            WeatherPeriod period,
            String locationName,
            String baseDate,
            String baseTime
    ) {
        validateGrid(nx, ny);
        validateForecastBase(baseDate, baseTime);
        return getWeather(nx, ny, period, locationName, baseDate, baseTime, baseDate);
    }

    private WeatherDto getWeather(
            int nx,
            int ny,
            WeatherPeriod period,
            String locationName,
            String baseDate,
            String baseTime,
            String targetDate
    ) {
        ForecastPayload response = requestForecast(nx, ny, baseDate, baseTime, targetDate);
        LocalDate date = LocalDate.parse(targetDate, DateTimeFormatter.BASIC_ISO_DATE);
        LocalDateTime at = date.atTime(period.getTargetHour(), 0);
        WeatherDto weather = forecastPoint(response, parseHourlyForecasts(response, date), payloadRange(response, targetDate),
                at, period.getLabel());
        int dayOffset = Math.max(0, Math.min(2,
                (int) java.time.temporal.ChronoUnit.DAYS.between(
                        koreanNow().toLocalDate(), LocalDate.parse(targetDate, DateTimeFormatter.BASIC_ISO_DATE))));
        SafetyInsightDto safetyInsight = weatherSafetyService.getSafetyInsight(locationName, dayOffset);
        return context(weather, safetyInsight, safelyGetAirQuality(locationName), at, at.plusHours(1));
    }

    private URI forecastUri(int nx, int ny, String baseDate, String baseTime, int rows) {
        String encodedApiKey = normalizePublicDataServiceKey(apiKey);

        return UriComponentsBuilder.fromUriString(baseUrl + "/getVilageFcst")
                .queryParam("serviceKey", encodedApiKey)
                .queryParam("pageNo", 1)
                .queryParam("numOfRows", rows)
                .queryParam("dataType", "JSON")
                .queryParam("base_date", baseDate)
                .queryParam("base_time", baseTime)
                .queryParam("nx", nx)
                .queryParam("ny", ny)
                .build(true)
                .toUri();
    }

    private ForecastPayload requestForecast(
            int nx,
            int ny,
            String baseDate,
            String baseTime,
            String targetDate
    ) {
        URI uri = forecastUri(nx, ny, baseDate, baseTime, 1500);

        log.debug(
                "기상청 API 요청: nx={}, ny={}, baseDate={}, baseTime={}, targetDate={}",
                nx, ny, baseDate, baseTime, targetDate
        );

        String snapshotKey = nx + ":" + ny;
        String fallbackKey = targetDate == null ? snapshotKey : snapshotKey + ":" + targetDate;
        String issueKey = snapshotKey + ":" + baseDate + baseTime + ":" + koreanNow().toLocalDate();
        try {
            ForecastPayload payload = issueReads.share(issueKey, () ->
                    issues.get(issueKey, key -> externalApiGuard.execute("kma-forecast", () -> {
                        String response = restTemplate.getForObject(uri, String.class);
                        return readForecast(validateForecastResponse(response), nx, ny, baseDate, baseTime);
                    })));
            if ("0200".equals(baseTime) && payload.ranges().containsKey(baseDate)) {
                morningRanges.put(snapshotKey + ":" + baseDate, new PublishedRange(payload.ranges().get(baseDate),
                        payload.forecastIssuedAt(), payload.fetchedAt().toString()));
            }
            if (!containsForecastDate(payload, targetDate)) {
                issues.asMap().remove(issueKey, payload);
                throw new IllegalStateException("요청한 날짜의 예보가 없습니다.");
            }
            // A valid tomorrow must not replace today's last known forecast with
            // an entire day of missing readings. Never splice two issues together.
            if (!payload.usable(targetDate)) {
                issues.asMap().remove(issueKey, payload);
                if (targetDate == null || latestForecastSnapshots.getIfPresent(fallbackKey) != null) {
                    throw new IllegalStateException("사용할 수 있는 시간별 예보가 없습니다.");
                }
                return payload;
            }
            if (!java.time.OffsetDateTime.parse(payload.forecastIssuedAt()).toInstant().isBefore(
                    clock.instant().minus(Duration.ofHours(4)))) {
                rememberSnapshot(snapshotKey, payload);
                for (String day : payload.hours().keySet()) {
                    if (payload.usable(day)) rememberSnapshot(snapshotKey + ":" + day, payload);
                }
            }
            return payload;
        } catch (RuntimeException e) {
            ForecastPayload snapshot = latestForecastSnapshots.getIfPresent(fallbackKey);
            if (snapshot != null
                    && Duration.between(snapshot.fetchedAt(), clock.instant()).compareTo(FALLBACK_MAX_AGE) <= 0
                    && containsForecastDate(snapshot, targetDate)) {
                log.warn(
                        "기상청 API 장애로 마지막 정상 예보 사용: nx={}, ny={}, fetchedAt={}",
                        nx, ny, snapshot.fetchedAt()
                );
                return snapshot.asFallback();
            }
            log.warn("기상청 단기예보를 확인하지 못했습니다.");
            throw new IllegalStateException(
                    "기상청 예보를 가져오지 못했고 사용 가능한 최근 자료도 없습니다.",
                    e
            );
        }
    }

    private JSONArray validateForecastResponse(String response) {
        return validateForecastResponse(response, false);
    }

    private JSONArray validateForecastResponse(String response, boolean observation) {
        if (response == null || response.isBlank()) {
            throw new IllegalStateException("기상청이 빈 응답을 반환했습니다.");
        }
        try {
            JSONObject responseNode = new JSONObject(response).getJSONObject("response");
            String resultCode = responseNode.getJSONObject("header").optString("resultCode", "00");
            if (observation && "03".equals(resultCode)) throw new AwaitingObservation();
            if (!"00".equals(resultCode)) {
                String resultMessage = responseNode.getJSONObject("header")
                        .optString("resultMsg", "원천 API 오류");
                throw new IllegalStateException("기상청 응답 오류: " + resultCode + " " + resultMessage);
            }
            JSONArray items = responseNode.getJSONObject("body").getJSONObject("items").getJSONArray("item");
            if (items.isEmpty()) throw new IllegalStateException("기상청이 빈 관측·예보를 반환했습니다.");
            return items;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("기상청 응답 형식이 계약과 다릅니다.", e);
        }
    }

    private void rememberSnapshot(String key, ForecastPayload payload) {
        latestForecastSnapshots.asMap().compute(key, (ignored, previous) -> {
            if (previous == null) return payload;
            int issue = previous.forecastIssuedAt().compareTo(payload.forecastIssuedAt());
            return issue > 0 || (issue == 0 && previous.fetchedAt().isAfter(payload.fetchedAt())) ? previous : payload;
        });
    }

    private boolean containsForecastDate(ForecastPayload payload, String targetDate) {
        if (targetDate != null) return payload.hours().containsKey(targetDate);
        LocalDate first = koreanNow().toLocalDate();
        return first.datesUntil(first.plusDays(3)).anyMatch(date ->
                payload.hours().containsKey(date.format(DateTimeFormatter.BASIC_ISO_DATE)));
    }

    /** Used by Spring's cache key expression; absolute KST date prevents midnight reuse. */
    public String forecastCacheDate(int dayOffset) {
        return koreanNow().toLocalDate().plusDays(dayOffset).toString();
    }

    private String forecastIssuedAt(String baseDate, String baseTime) {
        return LocalDateTime.parse(
                        baseDate + baseTime,
                        DateTimeFormatter.ofPattern("yyyyMMddHHmm")
                )
                .atZone(ZoneId.of("Asia/Seoul"))
                .toOffsetDateTime()
                .toString();
    }

    private void validateForecastBase(String baseDate, String baseTime) {
        if (baseDate == null || !baseDate.matches("\\d{8}")) {
            throw new IllegalArgumentException("baseDate는 yyyyMMdd 형식이어야 합니다.");
        }
        if (baseTime == null || !baseTime.matches("\\d{4}")) {
            throw new IllegalArgumentException("baseTime은 HHmm 형식이어야 합니다.");
        }

        int hour = Integer.parseInt(baseTime.substring(0, 2));
        int minute = Integer.parseInt(baseTime.substring(2, 4));
        if (minute != 0 || !List.of(2, 5, 8, 11, 14, 17, 20, 23).contains(hour)) {
            throw new IllegalArgumentException("baseTime은 0200, 0500, 0800, 1100, 1400, 1700, 2000, 2300 중 하나여야 합니다.");
        }
    }

    private void validateGrid(int nx, int ny) {
        if (nx < 1 || nx > 149 || ny < 1 || ny > 253) {
            throw new IllegalArgumentException("대한민국 예보 격자 범위의 위치만 조회할 수 있습니다.");
        }
    }

    private CompletableFuture<AirQualityInfo> readAir(String name) {
        return reads.start("air", () -> safelyGetAirQuality(name), AirQualityInfo.empty());
    }

    private AirQualityInfo safelyGetAirQuality(String locationName) {
        if (airQualityApiKey == null || airQualityApiKey.isBlank()) return AirQualityInfo.empty();
        try {
            return getAirQuality(locationName);
        } catch (RuntimeException ex) {
            log.warn("대기질 관측을 확인하지 못했습니다.");
            return AirQualityInfo.empty();
        }
    }

    private WeatherDto context(WeatherDto weather, SafetyInsightDto safety, AirQualityInfo air,
                               LocalDateTime start, LocalDateTime end) {
        if (safety == null) safety = SafetyInsightDto.empty();
        WarningReport report = safety.warnings();
        String title = report == null ? safety.weatherWarningTitle() : report.titlesAt(start, end);
        var reading = air.reading();
        return weather.toBuilder()
                .pm10Value(reading.pm10Value()).pm10Grade(reading.pm10Grade())
                .pm25Value(reading.pm25Value()).pm25Grade(reading.pm25Grade())
                .airQualityStation(reading.name()).airQualityObservedAt(reading.observedAt())
                .airQualityStationBasis(air.station().basis().name()).airQualityStationArea(air.station().area())
                .airQualityStatus(air.status(clock.instant(), koreanNow().toLocalDate(), start.toLocalDate()))
                .uvIndex(safety.uvAt(start)).pollenType(safety.pollenType()).pollenRiskLevel(safety.pollenRiskLevel())
                .warningReport(report).weatherWarningTitle(title)
                .weatherWarningDetails(report == null ? safety.weatherWarningDetails()
                        : "-".equals(title) ? "-" : report.region() + " · 기상청 특보 확인")
                .build();
    }

    private AirQualityInfo getAirQuality(String locationName) {
        WeatherArea area = WeatherArea.from(locationName);
        String sidoName = area.province();
        if (sidoName.isBlank() || "전남광주".equals(sidoName)) return AirQualityInfo.empty();
        String encodedApiKey = normalizePublicDataServiceKey(airQualityApiKey);

        URI uri = UriComponentsBuilder.fromUriString(airQualityBaseUrl + "/getCtprvnRltmMesureDnsty")
                .queryParam("serviceKey", encodedApiKey)
                .queryParam("returnType", "json")
                .queryParam("numOfRows", 1000)
                .queryParam("pageNo", 1)
                .queryParam("sidoName", UriUtils.encode(sidoName, StandardCharsets.UTF_8))
                .queryParam("ver", "1.3")
                .build(true)
                .toUri();

        log.debug("미세먼지 API 요청: sidoName={}", sidoName);

        var readings = airReadings.get(sidoName, key -> {
            var rows = parseAirQualityResponse(restTemplate.getForObject(uri, String.class));
            return rows.isEmpty() ? null : rows;
        });
        return readings == null ? AirQualityInfo.empty() : AirQualityInfo.select(readings, area, clock.instant());
    }

    /**
     * data.go.kr shows both Encoding and Decoding keys. Normalize either form so the gateway
     * receives exactly one layer of percent encoding (and never turns % into %25).
     */
    private String normalizePublicDataServiceKey(String serviceKey) {
        String decoded = UriUtils.decode(serviceKey.trim(), StandardCharsets.UTF_8);
        return UriUtils.encode(decoded, StandardCharsets.UTF_8);
    }

    private List<AirQualityInfo.Reading> parseAirQualityResponse(String response) {
        Instant collectedAt = clock.instant();
        JSONObject json = new JSONObject(response);
        String resultCode = json.getJSONObject("response").getJSONObject("header").optString("resultCode", "");
        if (!"00".equals(resultCode)) {
            throw new IllegalStateException("에어코리아 측정자료를 불러오지 못했습니다.");
        }
        JSONArray items = json
                .getJSONObject("response")
                .getJSONObject("body")
                .getJSONArray("items");

        List<AirQualityInfo.Reading> rows = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            String name = item.optString("stationName", "").strip();
            if (name.isBlank() || "-".equals(name)) continue;
            String pm10 = airQualityValue(item, "pm10");
            String pm25 = airQualityValue(item, "pm25");
            rows.add(new AirQualityInfo.Reading(name, pm10, airQualityHourlyGrade(item, "pm10", pm10),
                    pm25, airQualityHourlyGrade(item, "pm25", pm25),
                    airQualityObservedAt(item.optString("dataTime", "")), collectedAt));
        }
        return List.copyOf(rows);
    }

    private String airQualityValue(JSONObject item, String pollutant) {
        String flag = item.optString(pollutant + "Flag", "").trim();
        return flag.isBlank() || "-".equals(flag)
                ? normalizeNonNegativeMeasurement(item.optString(pollutant + "Value", "")) : "-";
    }

    private String normalizeNonNegativeMeasurement(String value) {
        String normalized = value == null ? "" : value.trim();
        if (!normalized.matches("\\d+(?:\\.\\d+)?")) return "-";
        try {
            return Double.isFinite(Double.parseDouble(normalized)) ? normalized : "-";
        } catch (NumberFormatException ignored) {
            return "-";
        }
    }

    private String airQualityHourlyGrade(JSONObject item, String pollutant, String value) {
        // pm*Grade is a 24-hour grade and must not label the current 1-hour value.
        String grade = item.optString(pollutant + "Grade1h", "").trim();
        return !"-".equals(value) && grade.matches("[1-4]") ? grade : "";
    }

    private static final DateTimeFormatter AIR_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
            .withResolverStyle(java.time.format.ResolverStyle.STRICT);

    private OffsetDateTime airQualityObservedAt(String value) {
        String text = value.strip();
        try {
            if (text.matches("\\d{4}-\\d\\d-\\d\\d 24:00")) {
                return LocalDate.parse(text.substring(0, 10)).plusDays(1).atStartOfDay(KOREA_ZONE).toOffsetDateTime();
            }
            return LocalDateTime.parse(text, AIR_TIME).atZone(KOREA_ZONE).toOffsetDateTime();
        } catch (java.time.DateTimeException ignored) {
            return null;
        }
    }

    private record PublishedRange(Map<String, String> values, String issuedAt, String fetchedAt) {}

    private record DailyRange(String min, String max, WeatherDto.RangeSource source) {
        static DailyRange empty() { return new DailyRange("-", "-", null); }
        boolean complete() { return !"-".equals(min) && !"-".equals(max); }

        DailyRange supplement(PublishedRange earlier) {
            if (earlier == null || complete()) return this;
            boolean addMin = "-".equals(min) && earlier.values().containsKey("TMN");
            boolean addMax = "-".equals(max) && earlier.values().containsKey("TMX");
            if (!addMin && !addMax) return this;
            String low = addMin ? earlier.values().get("TMN") : min;
            String high = addMax ? earlier.values().get("TMX") : max;
            if (!"-".equals(low) && !"-".equals(high) && Double.parseDouble(low) > Double.parseDouble(high)) return this;
            String fields = addMin && addMax ? "최저·최고" : addMin ? "최저" : "최고";
            return new DailyRange(low, high, new WeatherDto.RangeSource(fields, earlier.issuedAt(), earlier.fetchedAt()));
        }
    }

    private DailyRange payloadRange(ForecastPayload payload, String date) {
        Map<String, String> values = payload.ranges().getOrDefault(date, Map.of());
        return new DailyRange(values.getOrDefault("TMN", "-"), values.getOrDefault("TMX", "-"), null);
    }

    private CompletableFuture<DailyRange> displayRange(int nx, int ny, ForecastPayload payload, LocalDate date,
                                                       LocalDateTime requestedAt) {
        String target = date.format(DateTimeFormatter.BASIC_ISO_DATE);
        DailyRange current = payloadRange(payload, target);
        var issue = java.time.OffsetDateTime.parse(payload.forecastIssuedAt()).toLocalDateTime();
        if (current.complete() || payload.fallback() || !date.equals(requestedAt.toLocalDate())
                || !issue.toLocalDate().equals(date) || issue.getHour() <= 2) {
            return CompletableFuture.completedFuture(current);
        }
        return reads.start("daily-extremes", () -> {
            var earlier = morningRanges.get(nx + ":" + ny + ":" + target, ignored -> morningRange(nx, ny, target));
            return current.supplement(earlier);
        }, current);
    }

    private PublishedRange morningRange(int nx, int ny, String date) {
        URI uri = forecastUri(nx, ny, date, "0200", 400);
        JSONArray items = validateForecastResponse(restTemplate.getForObject(uri, String.class));
        Map<String, String> values = new HashMap<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject row = items.getJSONObject(i);
            String field = row.optString("category");
            if (!("TMN".equals(field) || "TMX".equals(field))
                    || !matchesSource(row, nx, ny, date, "0200")
                    || !date.equals(row.optString("fcstDate"))) continue;
            double value = row.optDouble("fcstValue", Double.NaN);
            if (Double.isFinite(value) && Math.abs(value) <= 100) addField(values, field, row.optString("fcstValue"));
        }
        return values.isEmpty() ? null : new PublishedRange(Map.copyOf(values),
                forecastIssuedAt(date, "0200"), clock.instant().toString());
    }

    private WeatherDto forecastPoint(ForecastPayload payload, List<HourlyForecast> points, DailyRange range,
                                     LocalDateTime time, String label) {
        HourlyForecast point = points.stream().filter(hour -> hour.time().equals(time)).findFirst()
                .orElseGet(() -> new HourlyForecast(time, null, null, null, null, null, null, 0));
        return pointWeather(point, payload, range, label);
    }

    private WeatherDto pointWeather(HourlyForecast point, ForecastPayload payload, DailyRange range,
                                    String label) {
        return WeatherDto.builder()
                .date(point.time().toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE))
                .time(point.time().toLocalTime().format(DateTimeFormatter.ofPattern("HHmm")))
                .periodLabel(label)
                .sky(Objects.toString(point.sky(), "-")).pty(Objects.toString(point.pty(), "-"))
                .tmp(Objects.toString(point.temperature(), "-"))
                .tmn(range.min()).tmx(range.max()).rangeSource(range.source())
                .pop(Objects.toString(point.pop(), "-")).reh(Objects.toString(point.humidity(), "-"))
                .wsd(Objects.toString(point.wind(), "-"))
                .dataSourceName(KMA_SOURCE_NAME).dataSourceUrl(KMA_SOURCE_URL)
                .forecastIssuedAt(payload.forecastIssuedAt()).dataFetchedAt(payload.fetchedAt().toString())
                .fallbackData(payload.fallback()).sourceFieldCount(point.sourceFieldCount()).build();
    }

    private LocalDate parseDecisionDate(String value, LocalDate today) {
        LocalDate date;
        try {
            date = value == null || value.isBlank() ? today : LocalDate.parse(value);
        } catch (Exception e) {
            throw new IllegalArgumentException("날짜는 yyyy-MM-dd 형식으로 입력해주세요.");
        }
        if (date.isBefore(today) || date.isAfter(today.plusDays(2))) {
            throw new IllegalArgumentException("예보는 오늘부터 모레까지만 지원합니다.");
        }
        return date;
    }

    private LocalTime parseDecisionTime(String value) {
        try {
            String normalized = value == null || value.isBlank() ? "18:00" : value.trim();
            return LocalTime.parse(normalized, DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(java.time.format.ResolverStyle.STRICT));
        } catch (Exception e) {
            throw new IllegalArgumentException("시간은 HH:mm 형식으로 입력해주세요.");
        }
    }

    private List<HourlyForecast> parseHourlyForecasts(ForecastPayload payload, LocalDate targetDate) {
        return payload.hours().getOrDefault(targetDate.format(DateTimeFormatter.BASIC_ISO_DATE), List.of());
    }

    private static boolean matchesSource(JSONObject row, int nx, int ny, String date, String time) {
        return date.equals(row.optString("baseDate")) && time.equals(row.optString("baseTime"))
                && Integer.toString(nx).equals(row.optString("nx")) && Integer.toString(ny).equals(row.optString("ny"));
    }

    private static void addField(Map<String, String> fields, String key, String value) {
        String previous = fields.putIfAbsent(key, value);
        if (previous != null && !previous.equals(value)) {
            throw new IllegalStateException("같은 발표에서 서로 다른 예보 값이 반환됐습니다.");
        }
    }

    /** Validate and group the source once for all consumers of the same grid and issue. */
    private ForecastPayload readForecast(JSONArray items, int nx, int ny, String baseDate, String baseTime) {
        String issuedAt = forecastIssuedAt(baseDate, baseTime);
        Map<String, Map<String, String>> valuesByTime = new java.util.TreeMap<>();
        Map<String, Map<String, String>> ranges = new HashMap<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.getJSONObject(i);
            if (!matchesSource(item, nx, ny, baseDate, baseTime)) continue;
            String field = item.optString("category");
            String date = item.optString("fcstDate");
            String time = item.optString("fcstTime");
            if (date.length() != 8 || time.length() != 4) continue;
            if ("TMN".equals(field) || "TMX".equals(field)) {
                double value = item.optDouble("fcstValue", Double.NaN);
                if (Double.isFinite(value) && Math.abs(value) <= 100) {
                    addField(ranges.computeIfAbsent(date, ignored -> new HashMap<>()), field, item.optString("fcstValue"));
                }
            } else if (CORE_FIELDS.contains(field)) {
                addField(valuesByTime.computeIfAbsent(date + time, ignored -> new HashMap<>()),
                        field, item.optString("fcstValue"));
            }
        }
        Map<String,List<HourlyForecast>> days = new HashMap<>();
        for (var entry : valuesByTime.entrySet()) {
            String key = entry.getKey();
            if (!isValidTimestamp(key)) continue;
            LocalDateTime at = LocalDateTime.parse(key, KMA_TIMESTAMP);
            Map<String, String> values = entry.getValue();
            Integer pop = parseForecastInt(values.get("POP"), 0, 100);
            String pty = forecastCode(values.get("PTY"), Set.of("0", "1", "2", "3", "4"));
            Integer temperature = parseForecastInt(values.get("TMP"), -100, 100);
            Integer humidity = parseForecastInt(values.get("REH"), 0, 100);
            Double wind = parseForecastWind(values.get("WSD"));
            String sky = forecastCode(values.get("SKY"), Set.of("1", "3", "4"));
            int available = (int) java.util.stream.Stream.of(temperature, pop, pty, humidity, wind, sky)
                    .filter(Objects::nonNull).count();
            days.computeIfAbsent(key.substring(0,8), ignored -> new ArrayList<>())
                    .add(new HourlyForecast(at, pop, pty, temperature, humidity, wind, sky, available));
        }
        if (days.isEmpty()) throw new IllegalStateException("유효 시각이 있는 예보가 없습니다.");
        ranges.replaceAll((date, range) -> Map.copyOf(range));
        days.replaceAll((date, hours) -> List.copyOf(hours));
        return new ForecastPayload(Map.copyOf(days), Map.copyOf(ranges), issuedAt, clock.instant(), false);
    }

    private boolean hasPrecipitationRisk(HourlyForecast forecast) {
        return (forecast.pty() != null && !"0".equals(forecast.pty()))
                || (forecast.pop() != null && forecast.pop() >= 60);
    }

    private String buildHourlyPrecipitationSummary(
            List<HourlyForecast> forecasts, List<HourlyForecast> rainHours
    ) {
        if (rainHours.isEmpty()) {
            if (forecasts.stream().allMatch(hour -> hour.pop() == null && hour.pty() == null)) {
                return "강수 정보 없음";
            }
            if (forecastSpan(forecasts) > forecasts.size()
                    || forecasts.stream().anyMatch(hour -> hour.pop() == null || hour.pty() == null)) {
                return "강수 정보 일부 없음";
            }
            return "뚜렷한 강수 시간대 없음";
        }
        List<String> intervals = new ArrayList<>();
        for (int i = 0; i < rainHours.size(); i++) {
            HourlyForecast first = rainHours.get(i);
            while (i + 1 < rainHours.size()
                    && rainHours.get(i).time().plusHours(1).equals(rainHours.get(i + 1).time())
                    && Objects.equals(first.pty(), rainHours.get(i + 1).pty())) {
                i++;
            }
            LocalDateTime until = rainHours.get(i).time().plusHours(1);
            String end = until.getHour() == 0 ? "24:00" : until.toLocalTime().toString();
            String type = first.pty() == null || "0".equals(first.pty())
                    ? "강수 가능성" : WeatherCondition.precipitation(first.pty()) + " 예보";
            intervals.add(first.time().toLocalTime() + "~" + end + " " + type);
        }
        if (forecastSpan(forecasts) > forecasts.size()
                || forecasts.stream().anyMatch(hour -> hour.pop() == null || hour.pty() == null)) {
            intervals.add("강수 정보 일부 없음");
        }
        return String.join(" · ", intervals);
    }

    private static int forecastSpan(List<HourlyForecast> hours) {
        if (hours.isEmpty()) return 0;
        return 1 + (int) Duration.between(hours.get(0).time(), hours.get(hours.size() - 1).time()).toHours();
    }

    private ForecastProvenanceDto hourlyProvenance(ForecastPayload payload, List<HourlyForecast> hourly) {
        return provenance(payload, hourly, forecastSpan(hourly), "첫 예보부터 마지막 예보까지");
    }

    private ForecastProvenanceDto provenance(ForecastPayload payload, List<HourlyForecast> hourly,
                                             int expectedHours, String scope) {
        int available = hourly.stream().mapToInt(HourlyForecast::sourceFieldCount).sum();
        int expected = expectedHours * 6;
        int completeness = expected == 0 ? 0 : (int) Math.round(available * 100.0 / expected);
        long ageSeconds = Math.max(0, Duration.between(payload.fetchedAt(), clock.instant()).getSeconds());
        String freshness = payload.fallback() ? "STALE_FALLBACK"
                : ageSeconds <= 900 ? "FRESH" : ageSeconds <= 3600 ? "RECENT" : "STALE";
        String quality = payload.fallback() || completeness < 70 ? "DEGRADED"
                : completeness == 100 ? "VERIFIED" : "PARTIAL";
        String notice = expectedHours == 0 ? "집계할 예보 시각이 없어요."
                : scope + " " + expectedHours + "개 정시 × 6항목 중 " + available + "개 확인"
                + " · 기온·하늘·강수형태·강수확률·습도·풍속 기준, 특보·공기질 제외";
        return new ForecastProvenanceDto(
                KMA_SOURCE_NAME, KMA_SOURCE_URL, payload.forecastIssuedAt(), payload.fetchedAt().toString(),
                ageSeconds, freshness, quality, completeness, payload.fallback(),
                (payload.fallback() ? "원천 장애로 마지막 정상 예보를 사용했습니다. " : "") + notice
        );
    }

    private List<LocalDateTime> decisionStarts(LocalDateTime now, LocalDateTime requested, int flexMinutes) {
        Set<LocalDateTime> starts = new LinkedHashSet<>();
        starts.add(requested);
        for (int hour = 0; hour < 24; hour++) starts.add(requested.toLocalDate().atTime(hour, 0));
        LocalDateTime minute = now.withSecond(0).withNano(0);
        return starts.stream().filter(start -> !start.isBefore(minute)
                && Math.abs(Duration.between(requested, start).toMinutes()) <= flexMinutes).toList();
    }

    private List<DecisionCandidate> buildDecisionCandidates(
            List<HourlyForecast> hourly, LocalDateTime requested, List<LocalDateTime> starts, int durationMinutes,
            ForecastPayload payload, Map<LocalDate, SafetyInsightDto> safetyByDate, AirQualityInfo air,
            TemperatureSensitivity sensitivity, ActivityType activity
    ) {
        Map<LocalDateTime, HourlyForecast> byTime = new HashMap<>();
        hourly.forEach(point -> byTime.put(point.time(), point));
        List<DecisionCandidate> candidates = new ArrayList<>();
        for (LocalDateTime start : starts) {
            long shift = Duration.between(requested, start).toMinutes();
            LocalDateTime end = start.plusMinutes(durationMinutes);
            // Evaluate every intersecting hourly interval. A dangerous hour cannot disappear in an average.
            List<WeatherDto> window = new ArrayList<>();
            Set<WarningReport.Alert> warnings = new LinkedHashSet<>();
            for (LocalDateTime tick = start.withMinute(0); tick.isBefore(end); tick = tick.plusHours(1)) {
                HourlyForecast point = byTime.get(tick);
                if (point == null || point.sourceFieldCount() != 6) {
                    window.clear();
                    break;
                }
                WeatherDto raw = pointWeather(point, payload, DailyRange.empty(), "일정").toBuilder()
                        .temperatureSensitivity(sensitivity).activityType(activity).build();
                LocalDateTime from = tick.isBefore(start) ? start : tick;
                LocalDateTime until = tick.plusHours(1).isAfter(end) ? end : tick.plusHours(1);
                var hour = context(raw, safetyByDate.get(tick.toLocalDate()), air, from, until);
                window.add(hour);
                // A later alert can apply even if a different hour determines the score.
                if (hour.getWarningReport() != null) {
                    hour.getWarningReport().alerts().stream()
                            .filter(alert -> alert.overlaps(from, until)).forEach(warnings::add);
                }
            }
            if (window.isEmpty()) continue;
            WeatherDto worst = window.stream().min(Comparator.comparingInt(WeatherDto::getOutingScore)).orElseThrow();
            int maxPop = window.stream().mapToInt(w -> Integer.parseInt(w.getPop())).max().orElseThrow();
            double maxWind = window.stream().mapToDouble(w -> Double.parseDouble(w.getWsd())).max().orElseThrow();
            String pty = window.stream().map(WeatherDto::getPty).filter(code -> !"0".equals(code))
                    .findFirst().orElse("0");
            List<String> packing = window.stream().map(WeatherDto::getEssentials).distinct().toList();
            String hold = window.stream().map(WeatherDto::getHoldReason).filter(s -> !s.isBlank()).findFirst().orElse("");
            String condition = window.stream().map(WeatherDto::getCondition).distinct()
                    .collect(java.util.stream.Collectors.joining(" → "));
            candidates.add(new DecisionCandidate(start, end, shift, worst.getOutingScore(), maxPop, pty,
                    window.get(0), worst, maxWind, condition, hold, packing, List.copyOf(warnings)));
        }
        return candidates;
    }

    private String buildDecisionRationale(DecisionCandidate baseline, DecisionCandidate recommended) {
        String feel = recommended.departure().getTemperatureSensitivity() == TemperatureSensitivity.NONE
                ? "추정 체감" : "개인 체감";
        String selected = recommended.start().toLocalTime() + " 기온 " + recommended.temperature()
                + "°C · " + feel + " " + recommended.apparentTemperature() + "°C"
                + " · 구간 최대 강수확률 " + recommended.maxPop() + "%";
        if (baseline == null) return "희망 시각은 예보 부족 또는 지난 시간 · " + selected;
        if (baseline == recommended) return "희망 시각과 같아요. " + selected;
        return "출발 기온 " + baseline.temperature() + "°C → " + recommended.temperature()
                + "°C · " + feel + " " + baseline.apparentTemperature() + "°C → " + recommended.apparentTemperature()
                + "°C · 구간 최대 강수확률 " + baseline.maxPop() + "% → " + recommended.maxPop() + "%"
                + (!"0".equals(baseline.pty()) && "0".equals(recommended.pty()) ? " · 비·눈 시간대 회피" : "");
    }

    private ForecastProvenanceDto decisionProvenance(ForecastPayload payload, List<HourlyForecast> hourly,
                                                      List<LocalDateTime> starts, int durationMinutes) {
        Set<LocalDateTime> expected = new LinkedHashSet<>();
        for (LocalDateTime start : starts) {
            LocalDateTime end = start.plusMinutes(durationMinutes);
            for (var tick = start.withMinute(0); tick.isBefore(end); tick = tick.plusHours(1)) {
                expected.add(tick);
            }
        }
        var covered = hourly.stream().filter(hour -> expected.contains(hour.time())).toList();
        return provenance(payload, covered, expected.size(), "비교 가능한 출발 구간에 필요한");
    }

    private Integer parseForecastInt(String value, int minimum, int maximum) {
        try {
            int parsed = Integer.parseInt(value);
            return parsed >= minimum && parsed <= maximum ? parsed : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private Double parseForecastWind(String value) {
        try {
            double parsed = Double.parseDouble(value);
            return Double.isFinite(parsed) && parsed >= 0 && parsed < 900 ? parsed : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private String forecastCode(String value, Set<String> supported) {
        return value != null && supported.contains(value) ? value : null;
    }

    private ForecastBase getForecastBase(LocalDateTime requestedAt) {
        LocalDateTime available = requestedAt.minusMinutes(10);
        if (available.getHour() < 2) {
            return new ForecastBase(available.toLocalDate().minusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE), "2300");
        }
        int hour = 2 + 3 * ((available.getHour() - 2) / 3);
        return new ForecastBase(available.toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE), String.format("%02d00", hour));
    }


    private LocalDateTime koreanNow() {
        return LocalDateTime.now(clock.withZone(KOREA_ZONE));
    }

    private record ForecastBase(String date, String time) {
    }

    private record ForecastPayload(
            Map<String,List<HourlyForecast>> hours,
            Map<String,Map<String,String>> ranges,
            String forecastIssuedAt,
            Instant fetchedAt,
            boolean fallback
    ) {
        boolean usable(String day) {
            if (day == null) return hours.keySet().stream().anyMatch(this::usable);
            return hours.getOrDefault(day, List.of()).stream().anyMatch(hour -> hour.sourceFieldCount() > 0);
        }

        private ForecastPayload asFallback() {
            return new ForecastPayload(hours, ranges, forecastIssuedAt, fetchedAt, true);
        }
    }

    private record HourlyForecast(
            LocalDateTime time,
            Integer pop,
            String pty,
            Integer temperature,
            Integer humidity,
            Double wind,
            String sky,
            int sourceFieldCount
    ) {
    }

    private record DecisionCandidate(
            LocalDateTime start,
            LocalDateTime end,
            long shiftMinutes,
            int score,
            int maxPop,
            String pty,
            WeatherDto departure,
            WeatherDto worst,
            double maxWind,
            String condition,
            String holdReason,
            List<String> packing,
            List<WarningReport.Alert> warnings
    ) {
        int temperature() {
            return Integer.parseInt(departure.getTmp());
        }

        Integer apparentTemperature() {
            return departure.getPersonalizedFeelsLikeTemperature();
        }

        WeatherDecisionDto.ScoreBasis scoreBasis() {
            var forecastAt = LocalDateTime.parse(worst.getDate() + worst.getTime(), KMA_TIMESTAMP)
                    .atZone(KOREA_ZONE).toOffsetDateTime();
            var factors = worst.getRiskFactors();
            var observation = factors.stream().anyMatch(factor -> "AIR_QUALITY".equals(factor.code()))
                    ? new WeatherDecisionDto.AirObservation(worst.getAirQualityStationLabel(), worst.getAirQualityObservedAt())
                    : null;
            return new WeatherDecisionDto.ScoreBasis(forecastAt.toString(),
                    WeatherDto.OUTING_BASE, WeatherDto.OUTING_FLOOR, factors, observation);
        }
    }
}
