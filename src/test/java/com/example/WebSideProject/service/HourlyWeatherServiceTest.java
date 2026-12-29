package com.example.WebSideProject.service;

import com.example.WebSideProject.dto.HourlyWeatherDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class HourlyWeatherServiceTest {

    @Test
    void exposesHourlyWeatherAndRainWindowAsPrimaryInformation() {
        WeatherService service = service(forecastResponse());

        HourlyWeatherDto hourly = service.getHourlyWeather(60, 127, "서울시청", 0);

        assertThat(hourly.hours()).hasSize(3);
        assertThat(hourly.minimumTemperature()).isEqualTo(18);
        assertThat(hourly.maximumTemperature()).isEqualTo(21);
        assertThat(hourly.maximumPrecipitationProbability()).isEqualTo(80);
        assertThat(hourly.precipitationSummary()).isEqualTo("10:00~11:00 비 예보 · 11:00~12:00 강수 가능성");
        assertThat(hourly.hours().get(1).humidity()).isEqualTo(82);
        assertThat(hourly.provenance().qualityStatus()).isEqualTo("VERIFIED");
        assertThat(hourly.provenance().completenessPercent()).isEqualTo(100);
    }

    @Test
    void rejectsDatesOutsideTheThreeDayForecast() {
        WeatherService service = service(forecastResponse());

        assertThatThrownBy(() -> service.getHourlyWeather(60, 127, "서울시청", 3))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("0부터 2");
    }

    @Test
    void missingMeasurementsRemainMissingInsteadOfBecomingDryCalmAndSunny() {
        JSONArray items = new JSONArray();
        addField(items, "0900", "TMP", "18");

        HourlyWeatherDto hourly = service(response(items)).getHourlyWeather(60, 127, "서울시청", 0);

        assertThat(hourly.hours()).singleElement().satisfies(hour -> {
            assertThat(hour.temperature()).isEqualTo(18);
            assertThat(hour.precipitationProbability()).isNull();
            assertThat(hour.humidity()).isNull();
            assertThat(hour.windSpeed()).isNull();
            assertThat(hour.precipitation()).isEqualTo("자료 없음");
            assertThat(hour.sky()).isEqualTo("자료 없음");
        });
        assertThat(hourly.maximumPrecipitationProbability()).isNull();
        assertThat(hourly.precipitationSummary()).isEqualTo("강수 정보 없음");
        assertThat(hourly.provenance().completenessPercent()).isEqualTo(17);
        assertThat(hourly.provenance().qualityStatus()).isEqualTo("DEGRADED");
        JsonNode json = new ObjectMapper().valueToTree(hourly);
        assertThat(json.path("maximumPrecipitationProbability").isNull()).isTrue();
        assertThat(json.path("hours").get(0).path("precipitationProbability").isNull()).isTrue();
        assertThat(json.path("hours").get(0).path("windSpeed").isNull()).isTrue();
    }

    @Test
    void malformedAndOutOfRangeMeasurementsAreNotCountedAsValidSourceFields() {
        JSONArray items = new JSONArray();
        String date = LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).format(DateTimeFormatter.BASIC_ISO_DATE);
        addHour(items, date, "0900", "-999", "-1", "9", "101", "NaN", "9");

        HourlyWeatherDto hourly = service(response(items)).getHourlyWeather(60, 127, "서울시청", 0);

        assertThat(hourly.hours()).singleElement().satisfies(hour -> {
            assertThat(hour.temperature()).isNull();
            assertThat(hour.precipitationProbability()).isNull();
            assertThat(hour.humidity()).isNull();
            assertThat(hour.windSpeed()).isNull();
            assertThat(hour.sky()).isEqualTo("자료 없음");
            assertThat(hour.precipitation()).isEqualTo("자료 없음");
        });
        assertThat(hourly.minimumTemperature()).isNull();
        assertThat(hourly.maximumTemperature()).isNull();
        assertThat(hourly.maximumPrecipitationProbability()).isNull();
        assertThat(hourly.headline()).isEqualTo("기온 자료 없음 · 강수 정보 없음");
        assertThat(hourly.provenance().completenessPercent()).isZero();
    }

    @Test
    void actualZeroMeasurementsRemainValidAndDistinctFromMissingValues() {
        JSONArray items = new JSONArray();
        String date = LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).format(DateTimeFormatter.BASIC_ISO_DATE);
        addHour(items, date, "0900", "0", "0", "0", "0", "0.0", "1");

        HourlyWeatherDto hourly = service(response(items)).getHourlyWeather(60, 127, "서울시청", 0);

        assertThat(hourly.hours()).singleElement().satisfies(hour -> {
            assertThat(hour.temperature()).isZero();
            assertThat(hour.precipitationProbability()).isZero();
            assertThat(hour.humidity()).isZero();
            assertThat(hour.windSpeed()).isZero();
            assertThat(hour.precipitation()).isEqualTo("없음");
            assertThat(hour.sky()).isEqualTo("맑음");
        });
        assertThat(hourly.minimumTemperature()).isZero();
        assertThat(hourly.maximumPrecipitationProbability()).isZero();
        assertThat(hourly.provenance().completenessPercent()).isEqualTo(100);
        assertThat(hourly.precipitationSummary()).isEqualTo("뚜렷한 강수 시간대 없음");
    }

    @Test
    void incompletePrecipitationDataDoesNotProduceADryWeatherSummary() {
        JSONArray items = new JSONArray();
        addField(items, "0900", "TMP", "18");
        addField(items, "0900", "POP", "0");

        HourlyWeatherDto hourly = service(response(items)).getHourlyWeather(60, 127, "서울시청", 0);

        assertThat(hourly.precipitationSummary()).isEqualTo("강수 정보 일부 없음");
        assertThat(hourly.hours().get(0).precipitation()).isEqualTo("자료 없음");
    }

    @Test
    void anEntireMissingHourCountsAgainstCompletenessAndPreventsAnAllClear() {
        var items = new JSONArray();
        String date = LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).format(DateTimeFormatter.BASIC_ISO_DATE);
        for (String time : List.of("1700","1900")) addHour(items, date, time, "11","0","0","70","2.0","1");
        var result = service(response(items)).getHourlyWeather(60,127,"서울",0);
        assertThat(result.hours()).hasSize(2);
        assertThat(result.precipitationSummary()).contains("일부 없음");
        assertThat(result.provenance().notice()).contains("3개 정시", "12개 확인");
        assertThat(result.provenance().completenessPercent()).isEqualTo(67);
        assertThat(result.provenance().qualityStatus()).isNotEqualTo("VERIFIED");
    }

    @Test
    void cannotMixTheWrongGridIssueOrUnattributedRowsIntoTheSelectedSnowForecast() {
        JSONArray items = new JSONArray();
        String date = LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).format(DateTimeFormatter.BASIC_ISO_DATE);
        for (String field : List.of("nx", "ny", "baseTime", "baseDate")) {
            addField(items, "1800", "PTY", "0");
            items.getJSONObject(items.length() - 1).put(field, field.startsWith("base") ? "9999" : "1");
        }
        addField(items, "1800", "PTY", "0");
        items.getJSONObject(items.length() - 1).put("baseTime", JSONObject.NULL);
        addHour(items, date, "1800", "-2", "30", "3", "75", "3.1", "4");
        addField(items, "1800", "PTY", "3");
        var selected = service(response(items)).getHourlyWeather(60, 127, "대전 유성구", 0);
        assertThat(selected.hours()).singleElement().satisfies(hour -> {
            assertThat(hour.getCondition()).isEqualTo("흐림 · 눈");
            assertThat(hour.precipitationProbability()).isEqualTo(30);
        });
        assertThat(selected.provenance().completenessPercent()).isEqualTo(100);
    }

    @Test
    void conflictingFieldsWithinOneIssueAreNeverTreatedAsACompleteForecast() {
        JSONArray items = new JSONArray();
        addField(items, "1800", "PTY", "0");
        addField(items, "1800", "PTY", "3");
        var weather = service(response(items));
        assertThatThrownBy(() -> weather.getHourlyWeather(60, 127, "서울", 0))
                .isInstanceOf(IllegalStateException.class);
    }

    private void addField(JSONArray items, String time, String category, String value) {
        items.put(new JSONObject()
                .put("fcstDate", LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).format(DateTimeFormatter.BASIC_ISO_DATE))
                .put("fcstTime", time)
                .put("category", category)
                .put("fcstValue", value));
    }

    private WeatherService service(String response) {
        WeatherService service = new WeatherService(
                new StubRestTemplate(response),
                mock(WeatherSafetyService.class),
                new ExternalApiGuard(
                        new SimpleMeterRegistry(), Runnable::run, java.time.Duration.ofSeconds(1)
                ),
                TestProviderReads.direct()
        );
        ReflectionTestUtils.setField(service, "apiKey", "test-key");
        ReflectionTestUtils.setField(service, "baseUrl", "https://weather.example.test");
        return service;
    }

    private String forecastResponse() {
        JSONArray items = new JSONArray();
        String date = LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).format(DateTimeFormatter.BASIC_ISO_DATE);
        addHour(items, date, "0900", "18", "20", "0", "55", "1.2", "1");
        addHour(items, date, "1000", "19", "80", "1", "82", "3.4", "4");
        addHour(items, date, "1100", "21", "70", "0", "76", "2.0", "3");
        return response(items);
    }

    private String response(JSONArray items) {
        return new JSONObject()
                .put("response", new JSONObject()
                        .put("header", new JSONObject().put("resultCode", "00"))
                        .put("body", new JSONObject()
                                .put("items", new JSONObject().put("item", items))))
                .toString();
    }

    private void addHour(
            JSONArray items,
            String date,
            String time,
            String temperature,
            String pop,
            String pty,
            String humidity,
            String wind,
            String sky
    ) {
        for (List<String> field : List.of(
                List.of("TMP", temperature), List.of("POP", pop), List.of("PTY", pty),
                List.of("REH", humidity), List.of("WSD", wind), List.of("SKY", sky)
        )) {
            items.put(new JSONObject()
                    .put("fcstDate", date)
                    .put("fcstTime", time)
                    .put("category", field.get(0))
                    .put("fcstValue", field.get(1)));
        }
    }

    private static final class StubRestTemplate extends RestTemplate {
        private final String response;

        private StubRestTemplate(String response) {
            this.response = response;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getForObject(URI url, Class<T> responseType) {
            return (T) KmaForecastFixture.forRequest(url, response);
        }
    }

    @Test
    void validTomorrowCannotPoisonTodaysFallbackOrPreventRecovery() {
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        var rest = new RestTemplate() {
            @Override
            public <T> T getForObject(URI url, Class<T> responseType) {
                int attempt = calls.incrementAndGet();
                JSONArray hours = new JSONArray();
                if (attempt == 2) {
                    addHour(hours, "20261230", "0900", "-999", "-999", "-999", "-999", "-999", "-999");
                } else {
                    addHour(hours, "20261230", "0900", attempt == 1 ? "4" : "6", "10", "0", "30", "2", "1");
                }
                addHour(hours, "20261231", "0900", "7", "20", "0", "44", "1", "3");
                return responseType.cast(KmaForecastFixture.forRequest(url, response(hours)));
            }
        };
        var service = new WeatherService(rest, mock(WeatherSafetyService.class),
                new ExternalApiGuard(new SimpleMeterRegistry(), Runnable::run, java.time.Duration.ofSeconds(1)),
                TestProviderReads.direct());
        ReflectionTestUtils.setField(service, "apiKey", "fixture");
        ReflectionTestUtils.setField(service, "baseUrl", "https://weather.example.test");
        var at0508 = java.time.Clock.fixed(java.time.Instant.parse("2026-12-29T20:08:00Z"), java.time.ZoneOffset.UTC);
        ReflectionTestUtils.setField(service, "clock", at0508);
        assertThat(service.getHourlyWeather(60, 127, "서울", 0).minimumTemperature()).isEqualTo(4);
        ReflectionTestUtils.setField(service, "clock", java.time.Clock.offset(at0508, java.time.Duration.ofMinutes(4)));
        assertThat(service.getHourlyWeather(60, 127, "서울", 1).minimumTemperature()).isEqualTo(7);
        var stale = service.getHourlyWeather(60, 127, "서울", 0);
        assertThat(stale.provenance().fallback()).isTrue();
        assertThat(stale.minimumTemperature()).isEqualTo(4);
        assertThat(service.getHourlyWeather(60, 127, "서울", 0).minimumTemperature()).isEqualTo(6);
        assertThat(calls.get()).isEqualTo(3);
    }

    @Test
    void positiveMissingWindCodeDoesNotCountAsAReading() {
        JSONArray items = new JSONArray();
        String date = LocalDate.now(java.time.ZoneId.of("Asia/Seoul")).format(DateTimeFormatter.BASIC_ISO_DATE);
        addHour(items, date, "0900", "3", "0", "0", "65", "999", "1");
        var hourly = service(response(items)).getHourlyWeather(60,127,"서울",0);
        assertThat(hourly.hours().get(0).windSpeed()).isNull();
        assertThat(hourly.provenance().completenessPercent()).isEqualTo(83);
    }
}
