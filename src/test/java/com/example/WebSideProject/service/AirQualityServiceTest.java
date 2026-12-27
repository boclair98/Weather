package com.example.WebSideProject.service;

import com.example.WebSideProject.dto.DailyWeatherDto;
import com.example.WebSideProject.dto.SafetyInsightDto;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AirQualityServiceTest {

    @Test
    void acceptsEncodingKeyWithoutDoubleEncodingAndAddsPmValues() {
        RoutingRestTemplate restTemplate = new RoutingRestTemplate();
        WeatherService service = service(restTemplate);

        DailyWeatherDto daily = service.getDailyWeather(61, 125, "서울 강남구 강남역", 0);

        assertThat(restTemplate.airQualityUri().getRawQuery())
                .contains("serviceKey=abc%2Bdef%2Fghi%3D%3D", "ver=1.3")
                .doesNotContain("%252B", "%252F", "%253D");
        assertThat(daily.morning().getPm10Value()).isEqualTo("31");
        assertThat(daily.morning().getPm25Value()).isEqualTo("14");
        assertThat(daily.morning().getAirQualityStation()).isEqualTo("강남구");
        assertThat(daily.morning().getPm10Grade()).isEqualTo("2");
        assertThat(daily.morning().getPm25Grade()).isEqualTo("1");
        assertThat(daily.morning().getAirQualityObservedAt()).isEqualTo("2026-10-25T12:00+09:00");
        assertThat(daily.morning().getAirQualityStationBasis()).isEqualTo("LOCATION_MATCH");
    }

    @Test
    void neverUsesTwentyFourHourGradesForHourlyMeasurements() {
        JSONObject item = stationItem();
        item.remove("pm10Grade1h");
        item.remove("pm25Grade1h");
        var weather = service(new RoutingRestTemplate(item)).getDailyWeather(61, 125, "서울 강남구", 0).morning();
        assertThat(weather.getPm10Value()).isEqualTo("31");
        assertThat(weather.getPm10Grade()).isEmpty();
        assertThat(weather.getPm25Grade()).isEmpty();
        assertThat(weather.getAirQualitySummary()).doesNotContain("좋음");
    }

    @Test
    void invalidOrFlaggedValuesCannotAdvertiseAGoodGrade() {
        for (String invalid : List.of("-", "", "-1", "NaN", "Infinity")) {
            JSONObject item = stationItem().put("pm10Value", invalid).put("pm25Flag", "장비점검");
            var weather = service(new RoutingRestTemplate(item)).getDailyWeather(61, 125, "서울 강남구", 0).morning();
            assertThat(weather.getPm10Value()).isEqualTo("-");
            assertThat(weather.getPm10Grade()).isEmpty();
            assertThat(weather.getPm25Value()).isEqualTo("-");
            assertThat(weather.getPm25Grade()).isEmpty();
        }
    }

    @Test
    void preservesMeasuredZeroAndLabelsAnUnmatchedStationAsRegionalReference() {
        JSONObject item = stationItem().put("pm10Value", "0").put("pm10Grade1h", "1").put("dataTime", "invalid");
        var weather = service(new RoutingRestTemplate(item)).getDailyWeather(61, 125, "서울 송파구", 0).morning();
        assertThat(weather.getPm10Value()).isEqualTo("0");
        assertThat(weather.getPm10Grade()).isEqualTo("1");
        assertThat(weather.getAirQualityStationBasis()).isEqualTo("REGIONAL_REFERENCE");
        assertThat(weather.getAirQualityObservedAt()).isEqualTo("-");
    }

    @Test
    void matchesTheAddressEvenWhenAPlaceNameContainsAnotherDistrict() {
        var unrelated = stationItem().put("stationName","중구").put("pm10Grade1h","1");
        var district = stationItem().put("stationName","강남구").put("pm10Grade1h","3");
        for (var route : List.of(new RoutingRestTemplate(unrelated, district), new RoutingRestTemplate(district, unrelated))) {
            var measured = service(route).getDailyWeather(61,125,"중구사진관 · 서울 강남구 역삼동",0).morning();
            assertThat(measured.getAirQualityStation()).isEqualTo("강남구");
            assertThat(measured.getAirQualityStationBasis()).isEqualTo("LOCATION_MATCH");
            assertThat(measured.getPm10Grade()).isEqualTo("3");
        }
    }

    @Test
    void usesTheVerifiedDistrictRegardlessOfProviderOrderAndReusesTheProvinceCache() {
        var elsewhere = current("읍내동").put("pm10Grade1h", "4");
        var district = current("노은동");
        for (var mock : List.of(new RoutingRestTemplate(elsewhere, district), new RoutingRestTemplate(district, elsewhere))) {
            var service = service(mock);
            var first = service.getDailyWeather(65, 100, "읍내동식당 · 대전광역시 유성구", 0).morning();
            var second = service.getDailyWeather(65, 100, "대전 대덕구", 0).morning();
            assertThat(first.getAirQualityStation()).isEqualTo("노은동");
            assertThat(first.getAirQualityStationBasis()).isEqualTo("DISTRICT_MATCH");
            assertThat(first.getAirQualityStationArea()).isEqualTo("대전 유성구");
            assertThat(first.isAirQualityRisk()).isFalse();
            assertThat(second.getAirQualityStation()).isEqualTo("읍내동");
            assertThat(second.isAirQualityRisk()).isTrue();
            assertThat(mock.airRequests).isOne();
            assertThat(mock.airQualityUri().getQuery()).contains("numOfRows=1000");
        }
    }

    @Test
    void keepsTheSpecificLocalObservationEvenWhenItIsOlder() {
        var elsewhere = current("경안동");
        var exact = current("별양동").put("dataTime", measuredAt(-4)).put("pm25Grade1h", "4");
        var nearestKnownArea = current("과천동");
        var service = service(new RoutingRestTemplate(elsewhere, exact, nearestKnownArea));
        var city = service.getDailyWeather(60, 120, "경기도 과천시", 0).morning();
        var local = service.getDailyWeather(60, 120, "경기도 과천시 별양동", 0).morning();
        assertThat(city.getAirQualityStation()).isEqualTo("과천동");
        assertThat(city.getAirQualityStationBasis()).isEqualTo("DISTRICT_MATCH");
        assertThat(local.getAirQualityStation()).isEqualTo("별양동");
        assertThat(local.getAirQualityStationBasis()).isEqualTo("LOCATION_MATCH");
        assertThat(local.getAirQualityStatus()).isEqualTo("DELAYED");
        assertThat(local.getPm25Display()).doesNotContain("나쁨");
        assertThat(local.isAirQualityRisk()).isFalse();
    }

    @Test
    void doesNotConflateHomonymsOrWardsWithinTheSameProvince() {
        var template = new RoutingRestTemplate(current("중앙동(경기)"), current("고색동"), current("광교동"));
        var service = service(template);
        var city = service.getDailyWeather(60, 120, "경기 여주시 중앙동", 0).morning();
        assertThat(city.getAirQualityStationBasis()).isEqualTo("LOCATION_MATCH");
        var other = service.getDailyWeather(60, 120, "경기 과천시 중앙동", 0).morning();
        assertThat(other.getAirQualityStationBasis()).isEqualTo("REGIONAL_REFERENCE");
        var ward = service.getDailyWeather(60, 120, "경기 수원시 영통구", 0).morning();
        assertThat(ward.getAirQualityStationArea()).isEqualTo("경기 수원시 영통구");
        assertThat(ward.getAirQualityStation()).isEqualTo("광교동");
    }

    @Test
    void identifiesRegionalReadingsButExcludesThemFromLocalRiskAndAdvice() {
        var partial = current("강남구").put("pm10Flag", "점검");
        var current = current("중구").put("pm25Grade1h", "4");
        var mock = new RoutingRestTemplate(current("종로구").put("dataTime", measuredAt(-7)), partial,
                current("서초구").put("dataTime", measuredAt(2)), current, current("동작구").put("dataTime", "시각 미확인"));
        var weather = service(mock).getDailyWeather(61, 125, "서울 송파구", 0).morning();
        assertThat(weather.getAirQualityStation()).isEqualTo("중구");
        assertThat(weather.getAirQualityStationArea()).isEqualTo("서울 중구");
        assertThat(weather.getAirQualityStatus()).isEqualTo("CURRENT");
        assertThat(weather.getAirQualitySummary()).contains("시·도 참고 관측", "매우 나쁨");
        assertThat(weather.isAirQualityRisk()).isFalse();
        assertThat(weather.getMaskAdvice()).contains("재확인");
        assertThat(weather.getSmartAlertSummary()).doesNotContain("대기질");
        assertThat(weather.getOutingScore()).isEqualTo(weather.toBuilder()
                .pm25Grade("").pm10Grade("").airQualityStatus("UNAVAILABLE").build().getOutingScore());
    }

    @Test
    void rejectedMeasurementTimesNeverBecomeCurrentAndNamelessRowsDoNotWin() {
        var mock = new RoutingRestTemplate(current(""), current("상대동(대전)").put("dataTime", measuredAt(1)));
        var forecast = service(mock).getDailyWeather(65, 100, "대전 유성구 상대동", 0).morning();
        assertThat(forecast.getAirQualityStation()).isEqualTo("상대동(대전)");
        assertThat(forecast.getAirQualityStationBasis()).isEqualTo("LOCATION_MATCH");
        assertThat(forecast.getAirQualityStatus()).isEqualTo("UNKNOWN_TIME");
        assertThat(forecast.getAirQualitySummary()).doesNotContain("좋음");
        assertThat(forecast.getPm10Display()).doesNotContain("보통");
    }

    @Test
    void strictMidnightRollsOverOnlyForAValidAirKoreaMidnight() {
        var mock = new RoutingRestTemplate(current("노은동").put("dataTime", "2026-12-31 24:00"),
                current("구성동").put("dataTime", "2026-12-31 extra 24:00"));
        var service = service(mock);
        assertThat(service.getDailyWeather(65, 100, "대전 유성구 노은동", 0).morning().getAirQualityObservedAt())
                .isEqualTo("2027-01-01T00:00+09:00");
        assertThat(service.getDailyWeather(65, 100, "대전 유성구 구성동", 0).morning().getAirQualityStatus())
                .isEqualTo("UNKNOWN_TIME");
    }

    @Test
    void neverTurnsFutureReadingsIntoLiveAlertsByWaitingForTheClock() {
        var zone = ZoneId.of("Asia/Seoul");
        var eleven = LocalDate.now(zone).atTime(11, 0).atZone(zone).toInstant();
        var template = new RoutingRestTemplate(current("강남구").put("pm10Grade1h", "4")
                .put("dataTime", eleven.atZone(zone).format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"))));
        var service = service(template);
        ReflectionTestUtils.setField(service, "clock", Clock.fixed(eleven.minusSeconds(60), zone));
        var early = service.getDailyWeather(61, 125, "서울 강남구", 0).morning();
        assertThat(early.getAirQualityStatus()).isEqualTo("UNKNOWN_TIME");
        ReflectionTestUtils.setField(service, "clock", Clock.fixed(eleven, zone));
        var cached = service.getDailyWeather(61, 125, "서울 강남구", 0).morning();
        assertThat(template.airRequests).isOne();
        assertThat(cached.getAirQualityStatus()).isEqualTo("UNKNOWN_TIME");
        assertThat(cached.isAirQualityRisk()).isFalse();
        var emptyCache = service(template);
        ReflectionTestUtils.setField(emptyCache, "clock", Clock.fixed(eleven, zone));
        var fresh = emptyCache.getDailyWeather(61, 125, "서울 강남구", 0).morning();
        assertThat(template.airRequests).isEqualTo(2);
        assertThat(fresh.getAirQualityStatus()).isEqualTo("CURRENT");
        assertThat(fresh.isAirQualityRisk()).isTrue();
    }

    @Test
    void anotherTownInSejongCannotDecideTheLocalAlert() {
        for (boolean bad : List.of(true, false)) {
            var nearby = current("부강면").put("pm10Grade1h", bad ? "1" : "4");
            var requested = current("조치원읍").put("pm10Grade1h", bad ? "4" : "1");
            for (var mock : List.of(new RoutingRestTemplate(nearby, requested), new RoutingRestTemplate(requested, nearby))) {
                var service = service(mock);
                var local = service.getDailyWeather(65, 100, "세종특별자치시 조치원읍", 0).morning();
                assertThat(local.getAirQualityStation()).isEqualTo("조치원읍");
                assertThat(local.getAirQualityStationBasis()).isEqualTo("LOCATION_MATCH");
                assertThat(local.isAirQualityRisk()).isEqualTo(bad);
                var other = service.getDailyWeather(65, 100, "세종 전동면", 0).morning();
                assertThat(other.getAirQualityStationBasis()).isEqualTo("REGIONAL_REFERENCE");
                assertThat(other.isAirQualityRisk()).isFalse();
            }
        }
    }

    @Test
    void resolvesTheRevisedIncheonDistrictsWithoutClaimingDistance() {
        var service = service(new RoutingRestTemplate(current("송림"), current("운서"),
                current("검단"), current("연희")));
        for (String district : List.of("검단구", "영종구", "제물포구", "서해구")) {
            var weather = service.getDailyWeather(61, 125, "인천광역시 " + district, 0).morning();
            assertThat(weather.getAirQualityStationArea()).isEqualTo("인천 " + district);
            assertThat(weather.getAirQualityStationBasis()).isEqualTo("DISTRICT_MATCH");
            assertThat(weather.getAirQualityStationLabel()).startsWith("인천 " + district + " ").endsWith(" 측정소");
        }
        assertThat(service.getDailyWeather(61, 125, "인천 중구", 0).morning().getAirQualityStationBasis())
                .isEqualTo("REGIONAL_REFERENCE");
    }

    private static JSONObject current(String stationName) {
        return stationItem().put("stationName", stationName).put("dataTime", measuredAt(0));
    }

    private static String measuredAt(int hourOffset) {
        return ZonedDateTime.now(ZoneId.of("Asia/Seoul")).plusHours(hourOffset)
                .format(DateTimeFormatter.ofPattern("uuuu-MM-dd HH:00"));
    }

    private WeatherService service(RoutingRestTemplate restTemplate) {
        WeatherSafetyService safetyService = mock(WeatherSafetyService.class);
        when(safetyService.getSafetyInsight(anyString(), anyInt())).thenReturn(SafetyInsightDto.empty());
        WeatherService service = new WeatherService(
                restTemplate,
                safetyService,
                new ExternalApiGuard(
                        new SimpleMeterRegistry(), Runnable::run, java.time.Duration.ofSeconds(1)
                ),
                TestProviderReads.direct()
        );
        ReflectionTestUtils.setField(service, "apiKey", "weather-key");
        ReflectionTestUtils.setField(service, "baseUrl", "https://weather.example.test");
        ReflectionTestUtils.setField(service, "airQualityApiKey", "abc%2Bdef%2Fghi%3D%3D");
        ReflectionTestUtils.setField(service, "airQualityBaseUrl", "https://air.example.test");

        return service;
    }

    private static JSONObject stationItem() {
        return new JSONObject().put("stationName", "강남구").put("dataTime", "2026-10-25 12:00")
                .put("pm10Value", "31").put("pm10Grade", "1").put("pm10Grade1h", "2")
                .put("pm25Value", "14").put("pm25Grade", "2").put("pm25Grade1h", "1");
    }

    private static final class RoutingRestTemplate extends RestTemplate {
        private URI airQualityUri;
        private int airRequests;
        private final List<JSONObject> airItems;

        private RoutingRestTemplate() { this(stationItem()); }

        private RoutingRestTemplate(JSONObject... airItems) { this.airItems = List.of(airItems); }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getForObject(URI url, Class<T> responseType) {
            if (url.getHost().startsWith("air.")) {
                airRequests++;
                airQualityUri = url;
                return (T) airQualityResponse();
            }
            return (T) KmaForecastFixture.forRequest(url, weatherResponse());
        }

        private URI airQualityUri() {
            return airQualityUri;
        }

        private String weatherResponse() {
            JSONArray items = new JSONArray();
            String date = LocalDate.now(ZoneId.of("Asia/Seoul")).format(DateTimeFormatter.BASIC_ISO_DATE);
            for (String time : List.of("0900", "1500", "2100")) {
                add(items, date, time, "TMP", "22");
                add(items, date, time, "POP", "10");
                add(items, date, time, "PTY", "0");
                add(items, date, time, "REH", "55");
                add(items, date, time, "WSD", "1.5");
                add(items, date, time, "SKY", "1");
            }
            return new JSONObject().put("response", new JSONObject()
                    .put("header", new JSONObject().put("resultCode", "00"))
                    .put("body", new JSONObject()
                            .put("items", new JSONObject().put("item", items)))).toString();
        }

        private String airQualityResponse() {
            JSONArray items = new JSONArray(airItems);
            return new JSONObject().put("response", new JSONObject()
                    .put("header", new JSONObject().put("resultCode", "00"))
                    .put("body", new JSONObject().put("items", items))).toString();
        }

        private void add(JSONArray items, String date, String time, String category, String value) {
            items.put(new JSONObject()
                    .put("fcstDate", date).put("fcstTime", time)
                    .put("category", category).put("fcstValue", value));
        }
    }
}
