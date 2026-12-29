package com.example.WebSideProject.service;

import com.example.WebSideProject.dto.SafetyInsightDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import com.example.WebSideProject.dto.WarningReport;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.util.UriUtils;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.HashMap;
import java.util.Map;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class WeatherSafetyService {

    private static final DateTimeFormatter API_HOUR = DateTimeFormatter.ofPattern("uuuuMMddHH").withResolverStyle(java.time.format.ResolverStyle.STRICT);
    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");

    @Value("${weather-safety.warning.api-key:}")
    private String warningApiKey;

    @Value("${weather-safety.warning.base-url:https://apis.data.go.kr/1360000/WthrWrnInfoService}")
    private String warningBaseUrl;

    @Value("${weather-safety.uv.api-key:}")
    private String uvApiKey;

    @Value("${weather-safety.uv.base-url:https://apis.data.go.kr/1360000/LivingWthrIdxServiceV5}")
    private String uvBaseUrl;

    @Value("${weather-safety.pollen.api-key:}")
    private String pollenApiKey;

    @Value("${weather-safety.pollen.base-url:https://apis.data.go.kr/1360000/HealthWthrIdxServiceV3}")
    private String pollenBaseUrl;

    private final RestTemplate restTemplate;
    private final ProviderReads reads;
    private Clock clock = Clock.systemUTC();

    private static final Duration BULLETIN_TTL = Duration.ofMinutes(2);
    private final AtomicLong nextPrefetchMillis = new AtomicLong();
    private final ConcurrentRead<LocalDate, RawBulletin> nationalReads = new ConcurrentRead<>();
    private final Cache<LocalDate, RawBulletin> bulletins = Caffeine.newBuilder()
            .maximumSize(2).expireAfterWrite(BULLETIN_TTL).build();
    private final Cache<String, Map<LocalDateTime,Integer>> uv = Caffeine.newBuilder()
            .maximumSize(100).expireAfterWrite(Duration.ofMinutes(30)).build();
    private final Cache<String, List<PollenInsight>> pollenCache = Caffeine.newBuilder()
            .maximumSize(100).expireAfterWrite(Duration.ofMinutes(30)).build();

    public SafetyInsightDto getSafetyInsight(String locationName, int dayOffset) {
        if (dayOffset < 0 || dayOffset > 2) {
            throw new IllegalArgumentException("dayOffset은 0부터 2까지만 지원합니다.");
        }

        LocalDateTime now = koreanNow();
        String area = areaCode(locationName);
        String cacheKey = area + ":" + now.format(API_HOUR);
        var radiation = area == null || isBlank(uvApiKey)
                ? null : reads.start("uv", () -> uv.get(cacheKey, key -> fetchUv(area, now)), Map.<LocalDateTime, Integer>of());
        List<CompletableFuture<List<PollenInsight>>> pollens = area == null || isBlank(pollenApiKey)
                ? List.of() : pollenEndpoints(now.getMonthValue()).stream()
                .map(endpoint -> reads.start("pollen",
                        () -> pollenCache.get(cacheKey + ":" + endpoint, key -> fetchPollen(area, now, endpoint)), null))
                .toList();
        var warnings = reads.start("warnings", () -> getWarnings(locationName),
                WarningReport.unavailable(WeatherArea.from(locationName).label()));
        Map<LocalDateTime,Integer> series = radiation == null ? Map.of() : radiation.join();
        if (series == null) series = Map.of();
        int index = maximumUv(series, now.toLocalDate().plusDays(dayOffset));
        PollenInsight pollen = pollens.stream()
                .map(CompletableFuture::join)
                .filter(java.util.Objects::nonNull)
                .map(days -> days.get(dayOffset))
                .max(Comparator.comparingInt(PollenInsight::level))
                .orElse(PollenInsight.empty());
        WarningReport report = warnings.join();
        String title = report.titlesAt(now, now.plusSeconds(1));
        return new SafetyInsightDto(index, pollen.type(), pollen.level(), title,
                "-".equals(title) ? "-" : report.region() + " · 기상청 특보 확인", report, series);
    }

    private Map<LocalDateTime,Integer> fetchUv(String area, LocalDateTime requestedAt) {
        try {
            String body = readIndex(uvBaseUrl + "/getUVIdxV5", uvApiKey, area, requestedAt);
            var values = parseUvSeries(body);
            return values.isEmpty() ? null : values;
        } catch (RuntimeException e) {
            log.warn("자외선지수 조회 실패. 기본 날씨만 제공합니다.");
            return null;
        }
    }

    private List<PollenInsight> fetchPollen(String area, LocalDateTime requestedAt, String endpoint) {
        try {
            String body = readIndex(pollenBaseUrl + "/" + endpoint, pollenApiKey, area, requestedAt);
            List<PollenInsight> days = java.util.stream.IntStream.rangeClosed(0, 2)
                    .mapToObj(day -> parsePollen(body, day, pollenType(endpoint))).toList();
            return days.stream().noneMatch(p -> p.level() >= 0) ? null : days;
        } catch (RuntimeException e) {
            log.warn("꽃가루지수 조회 실패. 기본 날씨만 제공합니다.");
            return null;
        }
    }

    private String readIndex(String url, String key, String area, LocalDateTime requestedAt) {
        URI uri = publicDataUri(url, key)
                .queryParam("pageNo", 1)
                .queryParam("numOfRows", 1)
                .queryParam("dataType", "JSON")
                .queryParam("areaNo", area)
                .queryParam("time", requestedAt.format(API_HOUR))
                .build(true).toUri();
        return restTemplate.getForObject(uri, String.class);
    }

    private record RegionMinute(WeatherArea region, LocalDateTime minute) {}

    // Never reuse a decision across raw publications or effective-minute boundaries.
    private record RawBulletin(JSONArray rows, String fetchedAt, Cache<RegionMinute, WarningReport> reports) {
        RawBulletin(JSONArray rows, String fetchedAt) {
            this(rows, fetchedAt, Caffeine.newBuilder().maximumSize(256).build());
        }

        WarningReport resolve(WeatherArea region, LocalDateTime now) {
            var point = new RegionMinute(region, now.truncatedTo(ChronoUnit.MINUTES));
            return reports.get(point, key ->
                    WarningBulletins.fromRows(rows, key.region(), key.minute(), fetchedAt));
        }
    }

    /** Prime only the national upstream, never a guessed location. A failed prefetch
     * is throttled separately and must not suppress an explicit regional request. */
    public void prefetchBulletins() {
        if (isBlank(warningApiKey)) return;
        long next = nextPrefetchMillis.get();
        long now = clock.millis();
        if (next > now) return;
        LocalDate date = koreanNow().toLocalDate();
        if (bulletins.getIfPresent(date) != null ||
                !nextPrefetchMillis.compareAndSet(next, now + BULLETIN_TTL.toMillis())) return;
        reads.start("national-warnings", () -> nationalBulletin(date), null);
    }

    public WarningReport getWarnings(String locationName) {
        WeatherArea region = WeatherArea.from(locationName);
        if (region.province().isBlank() || isBlank(warningApiKey)) return WarningReport.unavailable(region.label());
        try {
            LocalDate today = koreanNow().toLocalDate();
            RawBulletin raw = nationalBulletin(today);
            LocalDateTime now = koreanNow();
            if (raw != null && today.equals(now.toLocalDate())) {
                WarningReport report = raw.resolve(region, now);
                if ("UNAVAILABLE".equals(report.status())) bulletins.asMap().remove(today, raw);
                return report;
            }
        } catch (RuntimeException ex) {
            log.warn("기상특보 현황을 확인하지 못했습니다.");
        }
        return WarningReport.unavailable(region.label());
    }

    private RawBulletin nationalBulletin(LocalDate date) {
        return nationalReads.share(date, () -> bulletins.get(date, this::readBulletins));
    }

    private RawBulletin readBulletins(LocalDate date) {
        final int pageSize = 100;
        final int maxPages = 5;
        var combined = new JSONArray();
        var seen = new java.util.HashSet<String>();
        int expected = -1;
        for (int page = 1; page <= maxPages; page++) {
            URI uri = publicDataUri(warningBaseUrl + "/getWthrWrnMsg", warningApiKey)
                    .queryParam("pageNo", page).queryParam("numOfRows", pageSize)
                    .queryParam("dataType", "JSON")
                    .queryParam("fromTmFc", date.minusDays(6).format(DateTimeFormatter.BASIC_ISO_DATE))
                    .queryParam("toTmFc", date.format(DateTimeFormatter.BASIC_ISO_DATE))
                    .queryParam("stnId", 108).build(true).toUri();
            String raw = restTemplate.getForObject(uri, String.class);
            if (raw == null || raw.isBlank()) return null;
            JSONObject envelope = new JSONObject(raw);
            JSONObject response = envelope.getJSONObject("response");
            if (!"00".equals(response.getJSONObject("header").optString("resultCode"))) return null;
            JSONObject body = response.getJSONObject("body");
            JSONArray rows = body.getJSONObject("items").getJSONArray("item");
            int total = pageNumber(body, "totalCount");
            if (page == 1) expected = total;
            if (total <= 0 || total != expected || total > pageSize * maxPages
                    || pageNumber(body, "pageNo") != page || rows.isEmpty()) return null;
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.getJSONObject(i);
                String identity = row.optString("tmFc") + "/" + row.optString("tmSeq") + "/" + row.optString("t5");
                if (!seen.add(identity)) return null;
                combined.put(row);
            }
            if (combined.length() > expected) return null;
            if (combined.length() == expected) {
                return new RawBulletin(combined, clock.instant().toString());
            }
        }
        return null;
    }

    // Accept the portal's numeric and digit-string encodings, never guessed counts
    // or fractional values truncated by JSONObject.optInt.
    private static int pageNumber(JSONObject body, String field) {
        String digits = body.optString(field, "");
        return digits.matches("[0-9]{1,9}") ? Integer.parseInt(digits) : -1;
    }

    int parseUvIndex(String response, LocalDate targetDate) {
        return maximumUv(parseUvSeries(response), targetDate);
    }

    private int maximumUv(Map<LocalDateTime,Integer> series, LocalDate targetDate) {
        return series.entrySet().stream().filter(e -> e.getKey().toLocalDate().equals(targetDate))
                .mapToInt(Map.Entry::getValue).max().orElse(-1);
    }

    private Map<LocalDateTime,Integer> parseUvSeries(String response) {
        JSONArray items = responseItems(response);
        if (items.isEmpty()) return Map.of();
        JSONObject item = items.getJSONObject(0);
        LocalDateTime base = LocalDateTime.parse(item.getString("date"), API_HOUR);
        Map<LocalDateTime,Integer> values = new HashMap<>();
        for (int offset = 0; offset <= 75; offset += 3) {
            int value = parseInt(item.optString("h" + offset), -1);
            if (value >= 0) values.put(base.plusHours(offset), value);
        }
        return Map.copyOf(values);
    }

    PollenInsight parsePollen(String response, int dayOffset, String type) {
        JSONArray items = responseItems(response);
        if (items.isEmpty()) return PollenInsight.empty();
        JSONObject item = items.getJSONObject(0);
        String field = switch (dayOffset) {
            case 0 -> "today";
            case 1 -> "tomorrow";
            default -> "dayaftertomorrow";
        };
        int level = parseInt(item.optString(field), -1);
        return level >= 0 && level <= 3 ? new PollenInsight(type, level) : PollenInsight.empty();
    }

    private UriComponentsBuilder publicDataUri(String url, String apiKey) {
        String encodedKey = apiKey.contains("%")
                ? apiKey
                : UriUtils.encode(apiKey, StandardCharsets.UTF_8);
        return UriComponentsBuilder.fromUriString(url).queryParam("serviceKey", encodedKey);
    }

    private JSONArray responseItems(String response) {
        if (response == null || response.isBlank()) return new JSONArray();
        JSONObject body = new JSONObject(response)
                .optJSONObject("response")
                .optJSONObject("body");
        if (body == null) return new JSONArray();
        JSONObject items = body.optJSONObject("items");
        return items == null ? new JSONArray() : items.optJSONArray("item", new JSONArray());
    }

    // Public API windows for oak, pine and weeds. Outside the season the source has no reading.
    private List<String> pollenEndpoints(int month) {
        if (month >= 3 && month <= 6) return List.of("getOakPollenRiskIdxV3", "getPinePollenRiskIdxV3");
        if (month >= 8 && month <= 10) return List.of("getWeedsPollenRiskndxV3");
        return List.of();
    }

    private String pollenType(String endpoint) {
        if (endpoint.contains("Oak")) return "참나무";
        if (endpoint.contains("Pine")) return "소나무";
        return "잡초류";
    }

    private String areaCode(String locationName) {
        return switch (WeatherArea.from(locationName).province()) {
            case "부산" -> "2600000000";
            case "대구" -> "2700000000";
            case "인천" -> "2800000000";
            case "광주" -> "2900000000";
            case "대전" -> "3000000000";
            case "울산" -> "3100000000";
            case "세종" -> "3600000000";
            case "경기" -> "4100000000";
            case "강원" -> "5100000000";
            case "충북" -> "4300000000";
            case "충남" -> "4400000000";
            case "전북" -> "5200000000";
            case "전남" -> "4600000000";
            case "경북" -> "4700000000";
            case "경남" -> "4800000000";
            case "제주" -> "5000000000";
            case "서울" -> "1100000000";
            default -> null;
        };
    }

    private int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private LocalDateTime koreanNow() {
        return LocalDateTime.now(clock.withZone(KOREA_ZONE));
    }

    record PollenInsight(String type, int level) {
        static PollenInsight empty() {
            return new PollenInsight("-", -1);
        }
    }


}
