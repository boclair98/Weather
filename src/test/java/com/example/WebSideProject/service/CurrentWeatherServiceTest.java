package com.example.WebSideProject.service;

import com.example.WebSideProject.dto.CurrentWeatherDto;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class CurrentWeatherServiceTest {

    @Test
    void parsesKmaUltraShortObservation() {
        WeatherService service = service(observationResponse());

        CurrentWeatherDto current = service.parseCurrentWeather(observationResponse(), "강남역");

        assertThat(current.locationName()).isEqualTo("강남역");
        assertThat(current.temperature()).isEqualTo(27.4);
        assertThat(current.humidity()).isEqualTo(78);
        assertThat(current.windSpeed()).isEqualTo(3.2);
        assertThat(current.precipitationType()).isEqualTo("비");
        assertThat(current.oneHourPrecipitation()).isEqualTo("1.5");
        assertThat(current.observedAt()).isEqualTo("2026-08-13T14:00+09:00");
    }

    @Test
    void rejectsObservationWithoutRequiredFields() {
        WeatherService service = service(observationResponse());
        JSONArray items = new JSONArray().put(item("PTY", "0"));
        String incomplete = response(items);

        assertThatThrownBy(() -> service.parseCurrentWeather(incomplete, "서울"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("필수 관측값");
    }

    @Test
    void missingPrecipitationIsNotReportedAsZeroOrNoRain() {
        JSONArray items = new JSONArray().put(item("T1H", "20"))
                .put(item("REH", "50")).put(item("WSD", "0"));
        var current = service(response(items)).parseCurrentWeather(response(items), "서울");
        assertThat(current.oneHourPrecipitation()).isEqualTo("-");
        assertThat(current.precipitationType()).isEqualTo("정보 없음");
        assertThat(current.headline()).isEqualTo("강수 관측 정보 없음");
        assertThat(current.advice()).doesNotContain("강수가 확인", "큰 불편 신호는 없");
    }

    @Test
    void malformedPrecipitationKeepsValidTemperatureButDoesNotInventRain() {
        JSONArray items = new JSONArray().put(item("T1H", "0"))
                .put(item("REH", "0")).put(item("WSD", "0"))
                .put(item("RN1", "-999")).put(item("PTY", "9"));
        var current = service(response(items)).parseCurrentWeather(response(items), "서울");
        assertThat(current.temperature()).isZero();
        assertThat(current.oneHourPrecipitation()).isEqualTo("-");
        assertThat(current.precipitationType()).isEqualTo("정보 없음");
    }

    @Test
    void rejectsNonFiniteAndOutOfRangeCoreObservations() {
        for (List<String> invalid : List.of(List.of("NaN", "50", "1"), List.of("Infinity", "50", "1"),
                List.of("20", "101", "1"), List.of("20", "-1", "1"), List.of("20", "50", "-1"),
                List.of("-999", "50", "1"))) {
            JSONArray items = new JSONArray().put(item("T1H", invalid.get(0)))
                    .put(item("REH", invalid.get(1))).put(item("WSD", invalid.get(2)));
            assertThatThrownBy(() -> service(response(items)).parseCurrentWeather(response(items), "서울"))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void currentCacheCoalescesEqualRequestsButNotOtherNamesOrANewKoreanHour() {
        RestTemplate client = mock(RestTemplate.class);
        org.mockito.Mockito.when(client.getForObject(org.mockito.ArgumentMatchers.any(URI.class), org.mockito.ArgumentMatchers.eq(String.class)))
                .thenReturn(observationResponse().replace("20260813","20261226").replace("1400","2300"),
                        observationResponse().replace("20260813","20261226").replace("1400","2300"),
                        observationResponse().replace("20260813","20261227").replace("1400","0000"));
        var service = new WeatherService(client, mock(WeatherSafetyService.class),
                new ExternalApiGuard(new SimpleMeterRegistry(), Runnable::run, Duration.ofSeconds(1)), TestProviderReads.direct());
        ReflectionTestUtils.setField(service, "apiKey", "test-key");
        ReflectionTestUtils.setField(service, "baseUrl", "https://weather.example.test");
        ReflectionTestUtils.setField(service, "clock", java.time.Clock.fixed(java.time.Instant.parse("2026-12-26T15:09:00Z"), java.time.ZoneOffset.UTC));
        var first = service.getCurrentWeather(60, 127, "을지로3가역");
        assertThat(first.fetchedAt()).isEqualTo("2026-12-27T00:09+09:00");
        assertThat(service.getCurrentWeather(60, 127, "을지로3가역")).isSameAs(first);
        assertThat(service.getCurrentWeather(60, 127, "종로3가역").locationName()).isEqualTo("종로3가역");
        ReflectionTestUtils.setField(service, "clock", java.time.Clock.fixed(java.time.Instant.parse("2026-12-26T15:10:00Z"), java.time.ZoneOffset.UTC));
        assertThat(service.getCurrentWeather(60, 127, "을지로3가역")).isNotSameAs(first);
        org.mockito.Mockito.verify(client, org.mockito.Mockito.times(3))
                .getForObject(org.mockito.ArgumentMatchers.any(URI.class), org.mockito.ArgumentMatchers.eq(String.class));
    }

    @Test
    void ignoresAnotherGridEvenWhenTheObservationTimeMatches() {
        var items = new JSONArray().put(item("T1H","27")).put(item("REH","70")).put(item("WSD","3"))
                .put(item("T1H","-20").put("nx",61)).put(item("PTY","3").put("ny",128));
        var service = new WeatherService(new StubRestTemplate(response(items)), mock(WeatherSafetyService.class),
                new ExternalApiGuard(new SimpleMeterRegistry(), Runnable::run, Duration.ofSeconds(1)), TestProviderReads.direct());
        ReflectionTestUtils.setField(service, "apiKey", "test-key");
        ReflectionTestUtils.setField(service, "baseUrl", "https://weather.example.test");
        ReflectionTestUtils.setField(service, "clock", java.time.Clock.fixed(java.time.Instant.parse("2026-08-13T05:45:00Z"), java.time.ZoneOffset.UTC));
        var reading = service.getCurrentWeather(60, 127, "서울");
        assertThat(reading.temperature()).isEqualTo(27);
        assertThat(reading.precipitationType()).isEqualTo("정보 없음");
    }

    @Test
    void fallbackSnapshotCannotLeakAnotherLocationNameOnTheSameGrid() {
        RestTemplate client = mock(RestTemplate.class);
        org.mockito.Mockito.when(client.getForObject(org.mockito.ArgumentMatchers.any(URI.class), org.mockito.ArgumentMatchers.eq(String.class)))
                .thenReturn(observationResponse()).thenThrow(new IllegalStateException("fixture outage"));
        var service = new WeatherService(client, mock(WeatherSafetyService.class),
                new ExternalApiGuard(new SimpleMeterRegistry(), Runnable::run, Duration.ofSeconds(1)), TestProviderReads.direct());
        ReflectionTestUtils.setField(service, "apiKey", "test-key");
        ReflectionTestUtils.setField(service, "baseUrl", "https://weather.example.test");
        ReflectionTestUtils.setField(service, "clock", java.time.Clock.fixed(java.time.Instant.parse("2026-08-13T05:45:00Z"), java.time.ZoneOffset.UTC));
        service.getCurrentWeather(60, 127, "을지로3가역");
        assertThatThrownBy(() -> service.getCurrentWeather(60, 127, "종로3가역"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(service.getCurrentWeather(60, 127, "을지로3가역").locationName()).isEqualTo("을지로3가역");
    }

    @Test
    void neverCombinesObservationsAcrossTimesOrReusesCurrentWordingInFallback() {
        JSONArray items = new JSONArray().put(item("T1H", "13")).put(item("REH", "70"))
                .put(item("WSD", "1")).put(item("PTY", "3").put("baseTime", "1300"));
        var service = service(response(items));
        var point = service.parseCurrentWeather(response(items), "서울");
        assertThat(point.precipitationType()).isEqualTo("정보 없음");
        assertThat(service.parseCurrentWeather(observationResponse(), "서울").asFallback().headline())
                .doesNotContain("관측 중");
        assertThatThrownBy(() -> service.parseCurrentWeather(response(items).replace("1400", "2400"), "서울"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.parseCurrentWeather(response(items).replace("20260813","20260230"), "서울"))
                .isInstanceOf(IllegalStateException.class);
    }

    private WeatherService service(String response) {
        WeatherService service = new WeatherService(
                new StubRestTemplate(response), mock(WeatherSafetyService.class),
                new ExternalApiGuard(new SimpleMeterRegistry(), Runnable::run, Duration.ofSeconds(1)),
                TestProviderReads.direct()
        );
        ReflectionTestUtils.setField(service, "apiKey", "test-key");
        ReflectionTestUtils.setField(service, "baseUrl", "https://weather.example.test");
        return service;
    }

    private String observationResponse() {
        JSONArray items = new JSONArray();
        for (List<String> field : List.of(
                List.of("T1H", "27.4"), List.of("REH", "78"), List.of("WSD", "3.2"),
                List.of("PTY", "1"), List.of("RN1", "1.5")
        )) {
            items.put(item(field.get(0), field.get(1)));
        }
        return response(items);
    }

    private JSONObject item(String category, String value) {
        return new JSONObject()
                .put("nx", 60).put("ny", 127)
                .put("baseDate", "20260813")
                .put("baseTime", "1400")
                .put("category", category)
                .put("obsrValue", value);
    }

    private String response(JSONArray items) {
        return new JSONObject().put("response", new JSONObject()
                .put("header", new JSONObject().put("resultCode", "00"))
                .put("body", new JSONObject().put("items", new JSONObject().put("item", items))))
                .toString();
    }

    private static final class StubRestTemplate extends RestTemplate {
        private final String response;

        private StubRestTemplate(String response) {
            this.response = response;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getForObject(URI url, Class<T> responseType) {
            return (T) response;
        }
    }

    @Test
    void lateObservationUsesThePreviousHourWithoutCachingItUnderTheNewKey() {
        RestTemplate client = mock(RestTemplate.class);
        org.mockito.Mockito.when(client.getForObject(org.mockito.ArgumentMatchers.any(URI.class), org.mockito.ArgumentMatchers.eq(String.class)))
                .thenReturn("{\"response\":{\"header\":{\"resultCode\":\"03\"}}}",
                        observationResponse().replace("1400", "1300"), observationResponse());
        var service = new WeatherService(client, mock(WeatherSafetyService.class),
                new ExternalApiGuard(new SimpleMeterRegistry(), Runnable::run, Duration.ofSeconds(1)), TestProviderReads.direct());
        ReflectionTestUtils.setField(service, "apiKey", "fixture");
        ReflectionTestUtils.setField(service, "baseUrl", "https://weather.example.test");
        ReflectionTestUtils.setField(service, "clock", java.time.Clock.fixed(java.time.Instant.parse("2026-08-13T05:10:00Z"), java.time.ZoneOffset.UTC));
        var previous = service.getCurrentWeather(60,127,"서울");
        assertThat(previous.fallback()).isTrue();
        assertThat(previous.observedAt()).contains("T13:00");
        var recovered = service.getCurrentWeather(60,127,"서울");
        assertThat(recovered.fallback()).isFalse();
        assertThat(recovered.observedAt()).contains("T14:00");
    }

    @Test
    void anOlderSnapshotDoesNotSkipAnAvailableHourOrExpireItOnTheNextOutage() {
        RestTemplate client = mock(RestTemplate.class);
        org.mockito.Mockito.when(client.getForObject(org.mockito.ArgumentMatchers.any(URI.class), org.mockito.ArgumentMatchers.eq(String.class)))
                .thenReturn(observationResponse().replace("1400", "1200"),
                        "{\"response\":{\"header\":{\"resultCode\":\"03\"}}}",
                        observationResponse().replace("1400", "1300"),
                        "{\"response\":{\"header\":{\"resultCode\":\"22\"}}}", observationResponse());
        var service = new WeatherService(client, mock(WeatherSafetyService.class),
                new ExternalApiGuard(new SimpleMeterRegistry(), Runnable::run, Duration.ofSeconds(1)), TestProviderReads.direct());
        ReflectionTestUtils.setField(service, "apiKey", "fixture");
        ReflectionTestUtils.setField(service, "baseUrl", "https://weather.example.test");
        ReflectionTestUtils.setField(service, "clock", java.time.Clock.fixed(java.time.Instant.parse("2026-08-13T04:05:00Z"), java.time.ZoneOffset.UTC));
        assertThat(service.getCurrentWeather(60,127,"서울").observedAt()).contains("T12:00");
        ReflectionTestUtils.setField(service, "clock", java.time.Clock.fixed(java.time.Instant.parse("2026-08-13T05:10:00Z"), java.time.ZoneOffset.UTC));
        for (int i = 0; i < 2; i++) {
            var previous = service.getCurrentWeather(60,127,"서울");
            assertThat(previous.fallback()).isTrue();
            assertThat(previous.observedAt()).contains("T13:00");
        }
        assertThat(service.getCurrentWeather(60,127,"서울").observedAt()).contains("T14:00");
        org.mockito.Mockito.verify(client, org.mockito.Mockito.times(5))
                .getForObject(org.mockito.ArgumentMatchers.any(URI.class), org.mockito.ArgumentMatchers.eq(String.class));
    }

    @Test
    void preservesLightPrecipitationAndNeverUsesMeasurementSentinels() {
        var service = service(observationResponse());
        var kinds = List.of("소나기", "빗방울", "빗방울·눈날림", "눈날림");
        for (int i = 0; i < kinds.size(); i++) {
            JSONArray readings = new JSONArray().put(item("T1H", "3")).put(item("REH", "70"))
                    .put(item("WSD", "2")).put(item("PTY", Integer.toString(i + 4))).put(item("RN1", "999"));
            var current = service.parseCurrentWeather(response(readings), "서울");
            assertThat(current.headline()).startsWith(kinds.get(i));
            assertThat(current.oneHourPrecipitation()).isEqualTo("-");
            assertThat(current.advice()).doesNotContain("자료가 없어요");
            readings.getJSONObject(2).put("obsrValue", "900");
            assertThatThrownBy(() -> service.parseCurrentWeather(response(readings), "서울"))
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}
