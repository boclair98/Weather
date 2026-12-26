package com.example.WebSideProject.service;

import com.example.WebSideProject.dto.WeatherDecisionDto;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class WeatherDecisionServiceTest {

    @Test
    void recommendsDryerDepartureAndExplainsTheImprovement() {
        WeatherService service = service(forecastResponse());

        WeatherDecisionDto decision = service.getDecisionWindow(
                60, 127, "을지로3가", LocalDate.of(2026, 10, 24).toString(), "18:00", 60, 60
        );

        assertThat(decision.recommendedStart()).isEqualTo("19:00");
        assertThat(decision.shiftMinutes()).isEqualTo(60);
        assertThat(decision.improvementPoints()).isGreaterThan(40);
        assertThat(decision.rationale()).contains("강수확률 90% → 10%", "비·눈 시간대 회피");
        assertThat(decision.candidates()).hasSize(3);
        assertThat(decision.candidates()).filteredOn(WeatherDecisionDto.WindowCandidate::recommended)
                .singleElement().extracting(WeatherDecisionDto.WindowCandidate::start)
                .isEqualTo("19:00");
        assertThat(decision.provenance().qualityStatus()).isEqualTo("VERIFIED");
    }

    @Test
    void whenScoresAndDepartureShiftsTiePreferLowerRainProbabilityThenLessWind() {
        String date = "2026-10-24";
        var tied = new JSONObject(forecastResponse());
        var items = tied.getJSONObject("response").getJSONObject("body").getJSONObject("items").getJSONArray("item");
        for (int index = 0; index < items.length(); index++) {
            var row = items.getJSONObject(index);
            if ("1700".equals(row.getString("fcstTime")) && "POP".equals(row.getString("category"))) {
                row.put("fcstValue", "5");
                assertThat(service(tied.toString()).getDecisionWindow(60,127,"서울",date,"18:00",60,60)
                        .recommendedStart()).isEqualTo("17:00");
                row.put("fcstValue", "10");
                assertThat(service(tied.toString()).getDecisionWindow(60,127,"서울",date,"18:00",60,60)
                        .recommendedStart()).isEqualTo("19:00");
                return;
            }
        }
        throw new AssertionError("Test requires precipitation readings");
    }

    @Test
    void rejectsUnsupportedScheduleRange() {
        WeatherService service = service(forecastResponse());

        assertThatThrownBy(() -> service.getDecisionWindow(
                60, 127, "을지로3가", LocalDate.of(2026, 10, 24).toString(), "18:00", 240, 60
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("180분");
    }

    @Test
    void unrelatedHoursCannotHideAnEntirelyMissingTimeInTheRequestedWindow() {
        var response = new JSONObject(forecastResponse());
        var items = response.getJSONObject("response").getJSONObject("body").getJSONObject("items").getJSONArray("item");
        for (int index = items.length() - 1; index >= 0; index--) {
            if ("1800".equals(items.getJSONObject(index).getString("fcstTime"))) items.remove(index);
        }
        var result = service(response.toString()).getDecisionWindow(60, 127, "서울","2026-10-24","18:00",0,60);
        assertThat(result.candidates()).isEmpty();
        assertThat(result.provenance().completenessPercent()).isZero();
        assertThat(result.provenance().notice()).contains("1개 정시", "0개 확인");
    }

    @Test
    void excludesIncompleteHoursInsteadOfRecommendingThemAsDryWeather() {
        JSONObject response = new JSONObject(forecastResponse());
        JSONArray items = response.getJSONObject("response").getJSONObject("body")
                .getJSONObject("items").getJSONArray("item");
        for (int index = items.length() - 1; index >= 0; index--) {
            JSONObject item = items.getJSONObject(index);
            if ("1900".equals(item.getString("fcstTime")) && "POP".equals(item.getString("category"))) {
                items.remove(index);
            }
        }

        WeatherDecisionDto decision = service(response.toString()).getDecisionWindow(
                60, 127, "을지로3가", LocalDate.of(2026, 10, 24).toString(), "18:00", 60, 60
        );

        assertThat(decision.candidates()).hasSize(2);
        assertThat(decision.candidates()).extracting(WeatherDecisionDto.WindowCandidate::start)
                .doesNotContain("19:00");
        assertThat(decision.recommendedStart()).isEqualTo("17:00");
        assertThat(decision.provenance().completenessPercent()).isLessThan(100);
    }

    @Test
    void aSingleFreezingHourRulesOutTheWholeWindowEvenWithZeroPrecipitationProbability() {
        JSONArray items = new JSONArray();
        addHour(items, "20261024", "1700", "17", "0", "0", "1.0");
        addHour(items, "20261024", "1800", "-11", "0", "0", "1.0");
        addHour(items, "20261024", "1900", "17", "0", "0", "1.0");
        String response = new JSONObject().put("response", new JSONObject()
                .put("header", new JSONObject().put("resultCode", "00"))
                .put("body", new JSONObject().put("items", new JSONObject().put("item", items)))).toString();
        WeatherDecisionDto result = service(response).getDecisionWindow(
                60, 127, "서울 중구", "2026-10-24", "17:00", 0, 180);
        assertThat(result.recommendedStart()).isNull();
        assertThat(result.recommendedScore()).isEqualTo(-1);
        assertThat(result.rationale()).contains("추위");
        assertThat(result.candidates()).singleElement().satisfies(point -> {
            assertThat(point.recommended()).isFalse();
            assertThat(point.score()).isLessThan(60);
        });
    }

    @Test
    void doesNotSubstituteTheNearestCandidateForAMissingRequestedTime() {
        var result = service(forecastResponse()).getDecisionWindow(
                60, 127, "서울 중구", "2026-10-24", "16:00", 60, 60);
        assertThat(result.requestedScore()).isEqualTo(-1);
        assertThat(result.recommendedStart()).isEqualTo("17:00");
        assertThat(result.rationale()).contains("예보 부족").doesNotContain("→");
    }

    @Test
    void considersNextDayWhenAnOutingCrossesMidnightAndRejectsInvalidStart() {
        JSONArray items = new JSONArray();
        addHour(items, "20261024", "2300", "20", "0", "0", "1");
        addHour(items, "20261025", "0000", "19", "10", "0", "2");
        String response = new JSONObject().put("response", new JSONObject()
                .put("header", new JSONObject().put("resultCode", "00"))
                .put("body", new JSONObject().put("items", new JSONObject().put("item", items)))).toString();
        var service = service(response);
        var decision = service.getDecisionWindow(60, 127, "서울", "2026-10-24", "23:30", 60, 60);
        assertThat(decision.candidates()).extracting(WeatherDecisionDto.WindowCandidate::start)
                .contains("23:30").doesNotContain("00:00");
        assertThat(decision.recommendedEnd()).isEqualTo("00:30");
        assertThatThrownBy(() -> service.getDecisionWindow(60, 127, "서울", "2026-10-24", "24:00", 0, 60))
                .isInstanceOf(IllegalArgumentException.class);
        var snow = service(response.replace("\"19\"", "\"-11\""));
        assertThat(snow.getDecisionWindow(60,127,"서울","2026-10-24","23:30",0,60).recommendedStart()).isNull();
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
        ReflectionTestUtils.setField(service, "clock", java.time.Clock.fixed(
                java.time.Instant.parse("2026-10-24T05:00:00Z"), java.time.ZoneOffset.UTC));
        ReflectionTestUtils.setField(service, "apiKey", "test-key");
        ReflectionTestUtils.setField(service, "baseUrl", "https://weather.example.test");
        return service;
    }

    private String forecastResponse() {
        JSONArray items = new JSONArray();
        String date = LocalDate.of(2026, 10, 24).format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
        addHour(items, date, "1700", "20", "20", "0", "7.5");
        addHour(items, date, "1800", "19", "90", "1", "3.0");
        addHour(items, date, "1900", "19", "10", "0", "2.0");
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
            String wind
    ) {
        for (List<String> field : List.of(
                List.of("TMP", temperature), List.of("POP", pop), List.of("PTY", pty),
                List.of("REH", "60"), List.of("WSD", wind), List.of("SKY", "3")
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
}
