package com.example.WebSideProject.service;

import com.example.WebSideProject.Enum.WeatherPeriod;
import com.example.WebSideProject.dto.HourlyWeatherDto;
import com.example.WebSideProject.dto.SafetyInsightDto;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.cache.annotation.AnnotationCacheOperationSource;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.interceptor.CacheInterceptor;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;

class WeatherServiceTimezoneTest {

    @Test
    void usesTheKoreanDateAndPreviousIssueAtMidnightEvenWithAUtcClock() {
        ForecastRestTemplate rest = new ForecastRestTemplate();
        WeatherService service = service(rest, "2026-10-23T15:05:00Z");

        HourlyWeatherDto hourly = service.getHourlyWeather(60, 127, "서울시청", 0);

        assertThat(hourly.forecastDate()).isEqualTo("2026-10-24");
        assertThat(rest.lastRequest.getQuery()).contains("base_date=20261023", "base_time=2300");

        assertThat(service.getWeather(60, 127, WeatherPeriod.MORNING, "서울시청").getDate())
                .isEqualTo("20261024");
        assertThat(rest.lastRequest.getQuery()).contains("base_date=20261023", "base_time=2300");
        assertThat(service.getPlannerDailyWeatherList(60, 127, "서울시청"))
                .extracting(day -> day.forecastDate())
                .containsExactly("20261024", "20261025", "20261026");
    }

    @Test
    void switchesTheDailyIssueAt0210KoreanTimeRatherThan0210Utc() {
        ForecastRestTemplate rest = new ForecastRestTemplate();
        WeatherService service = service(rest, "2026-10-23T17:09:00Z");
        service.getHourlyWeather(60, 127, "서울시청", 0);
        assertThat(rest.lastRequest.getQuery()).contains("base_date=20261023", "base_time=2300");

        ReflectionTestUtils.setField(service, "clock", utcClock("2026-10-23T17:10:00Z"));
        service.getHourlyWeather(60, 127, "서울시청", 0);
        assertThat(rest.lastRequest.getQuery()).contains("base_date=20261024", "base_time=0200");
    }

    @Test
    void validatesDecisionDatesAgainstTheKoreanDayAtUtcDateBoundaries() {
        WeatherService service = service(new ForecastRestTemplate(), "2026-10-23T15:05:00Z");

        assertThatThrownBy(() -> service.getDecisionWindow(
                60, 127, "서울시청", "2026-10-23", "18:00", 60, 60
        )).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("오늘부터 모레");
    }

    @Test
    void actualCacheInterceptorDoesNotReuseRelativeForecastsAcrossKoreanMidnight() {
        ForecastRestTemplate rest = new ForecastRestTemplate();
        WeatherService target = service(rest, "2026-10-24T14:59:00Z");
        CacheInterceptor interceptor = new CacheInterceptor();
        interceptor.setCacheManager(new ConcurrentMapCacheManager("weather", "plannerSource"));
        interceptor.setCacheOperationSources(new AnnotationCacheOperationSource());
        interceptor.afterPropertiesSet();
        interceptor.afterSingletonsInstantiated();
        ProxyFactory factory = new ProxyFactory(target);
        factory.setProxyTargetClass(true);
        factory.addAdvice(interceptor);
        WeatherService cached = (WeatherService) factory.getProxy();

        assertThat(cached.getHourlyWeather(60, 127, "서울시청", 0).forecastDate()).isEqualTo("2026-10-24");
        assertThat(cached.getDailyWeather(60, 127, "서울시청", 0).forecastDate()).isEqualTo("20261024");
        cached.getDailyWeather(60, 127, "서울시청", 1);
        cached.getPlannerDailyWeatherList(60, 127, "서울시청");
        cached.getWeather(60, 127, WeatherPeriod.MORNING, "서울시청");
        int beforeMidnight = rest.requests;
        cached.getHourlyWeather(60, 127, "서울시청", 0);
        assertThat(rest.requests).isEqualTo(beforeMidnight);

        ReflectionTestUtils.setField(target, "clock", utcClock("2026-10-24T15:01:00Z"));
        assertThat(cached.getHourlyWeather(60, 127, "서울시청", 0).forecastDate()).isEqualTo("2026-10-25");
        var today = cached.getDailyWeather(60, 127, "서울시청", 0);
        assertThat(today.forecastDate()).isEqualTo("20261025");
        assertThat(today.dayLabel()).isEqualTo("오늘");
        assertThat(cached.getPlannerDailyWeatherList(60, 127, "서울시청").get(0).forecastDate()).isEqualTo("20261025");
        assertThat(cached.getWeather(60, 127, WeatherPeriod.MORNING, "서울시청").getDate()).isEqualTo("20261025");
        assertThat(rest.requests).isEqualTo(beforeMidnight + 1);
    }

    @Test
    void sameDateFallbackIsPreservedButPreviousDateOnlySnapshotIsRejectedAfterMidnight() {
        ForecastRestTemplate rest = new ForecastRestTemplate();
        rest.onlyDate = "20261024";
        WeatherService service = service(rest, "2026-10-24T14:58:00Z");
        service.getHourlyWeather(60, 127, "서울시청", 0);
        rest.unavailable = true;
        ((com.github.benmanes.caffeine.cache.Cache<?, ?>) ReflectionTestUtils.getField(service, "issues")).invalidateAll();
        ReflectionTestUtils.setField(service, "clock", utcClock("2026-10-24T14:59:00Z"));
        assertThat(service.getHourlyWeather(60, 127, "서울시청", 0).provenance().fallback()).isTrue();

        ReflectionTestUtils.setField(service, "clock", utcClock("2026-10-24T15:01:00Z"));
        assertThatThrownBy(() -> service.getHourlyWeather(60, 127, "서울시청", 0))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("최근 자료도 없습니다");
        assertThatThrownBy(() -> service.getDailyWeather(60, 127, "서울시청", 0))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("최근 자료도 없습니다");
    }

    @Test
    void dateIsFixedForAllThreeDaysIfMidnightOccursDuringOneLookup() {
        var rest = new ForecastRestTemplate();
        var service = service(rest, "2026-10-24T14:59:59Z");
        var safety = (WeatherSafetyService) ReflectionTestUtils.getField(service, "weatherSafetyService");
        when(safety.getSafetyInsight("서울",0)).thenAnswer(call -> {
            ReflectionTestUtils.setField(service, "clock", utcClock("2026-10-24T15:00:02Z"));
            return SafetyInsightDto.empty();
        });
        assertThat(service.getPlannerDailyWeatherList(60,127,"서울")).extracting(day -> day.forecastDate())
                .containsExactly("20261024","20261025","20261026");
    }

    @Test
    void firstMailAndPreviewAgreeAtTheHourAcrossGapsAndBeforeMidnight() {
        var user = com.example.WebSideProject.entity.User.builder().nx(60).ny(127).locationName("서울").build();
        for (var sample : List.of(
                List.of("2026-10-24T00:00:59Z", "0900", "20261024"),
                List.of("2026-10-24T00:01:00Z", "1200", "20261024"),
                List.of("2026-10-24T14:59:59Z", "0900", "20261025"))) {
            var rest = new ForecastRestTemplate();
            var service = service(rest, sample.get(0));
            var edition = service.getDeliveryWeather(user, null);
            var delivered = edition.forecast();
            assertThat(edition.hourly().forecastDate().replace("-", "")).isEqualTo(sample.get(2));
            var preview = service.previewMail(60, 127, "서울", 0, user.getTemperatureSensitivity(), user.getActivityType());
            assertThat(delivered.getTime()).isEqualTo(sample.get(1));
            assertThat(delivered.getDate()).isEqualTo(sample.get(2));
            assertThat(preview.forecastTimeLabel()).startsWith(sample.get(1).substring(0, 2) + ":00");
            assertThat(preview.editionLabel()).startsWith("20261024".equals(sample.get(2)) ? "오늘" : "내일");
            assertThat(rest.requests).isOne();
        }
    }

    @Test
    void scheduledEditionRespectsTargetHourAndNeverUsesPastOrWrongDates() {
        var rest = new ForecastRestTemplate();
        var user = com.example.WebSideProject.entity.User.builder().nx(60).ny(127).locationName("서울").build();
        var service = service(rest, "2026-10-24T00:01:00Z");
        assertThat(service.getDeliveryWeather(user, WeatherPeriod.EVENING).forecast().getTime()).isEqualTo("2100");
        assertThat(service.getDeliveryWeather(user, WeatherPeriod.MORNING).forecast().getTime()).isEqualTo("1200");
        rest.onlyDate = "20261024";
        var limited = service(rest, "2026-10-24T14:59:59Z");
        assertThatThrownBy(() -> limited.previewMail(60, 127, "서울", 1, null, null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> limited.getDeliveryWeather(user, null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void noUsableHoursTodayDoNotTurnTheLetterIntoTomorrowsForecast() {
        var rest = new ForecastRestTemplate();
        var service = service(rest, "2026-10-23T20:08:00Z");
        assertThat(service.getHourlyWeather(60, 127, "서울", 0).minimumTemperature()).isEqualTo(18);
        rest.missingToday = true;
        ReflectionTestUtils.setField(service, "clock", utcClock("2026-10-23T20:12:00Z"));
        var preview = service.previewMail(60, 127, "서울", 0, null, null);
        assertThat(preview.editionLabel()).startsWith("오늘");
        assertThat(preview.fallback()).isTrue();
        var user = com.example.WebSideProject.entity.User.builder().nx(60).ny(127).locationName("서울").build();
        assertThat(service.getAlertWindow(user, WeatherPeriod.MORNING).hourly().provenance().fallback()).isTrue();
        assertThatThrownBy(() -> service(rest, "2026-10-23T20:12:00Z").getDeliveryWeather(user, null))
                .isInstanceOf(IllegalStateException.class);
        rest.missingToday = false;
        assertThat(service.previewMail(60, 127, "서울", 0, null, null).fallback()).isFalse();
    }

    @Test
    void fillsOnlyMissingSameGridDayExtremesWithoutReplacingTheNewerIssue() {
        ForecastRestTemplate rest = new ForecastRestTemplate();
        rest.missingLow = true;
        WeatherService service = service(rest, "2026-10-24T04:21:00Z");
        var day = service.getDailyWeather(60, 127, "서울");
        var point = day.morning();
        assertThat(point.getTmn()).isEqualTo("-3.0");
        assertThat(point.getTmx()).isEqualTo("20.0");
        assertThat(point.getRangeSource().fields()).isEqualTo("최저");
        assertThat(point.getRangeSource().issuedAt()).contains("T02:00");
        assertThat(point.getForecastIssuedAt()).contains("T11:00");
        var preview = service.previewMail(60, 127, "서울", 0, null, null);
        assertThat(preview.temperatureSummary()).contains("-3", "20");
        assertThat(preview.details()).anyMatch(d -> d.label().equals("하루 최저") && d.text().contains("02:00"));
        assertThat(service.getHourlyWeather(60,127,"서울",0).provenance().forecastIssuedAt()).contains("T11:00");
        assertThat(rest.requests).isEqualTo(2);
    }

    @Test
    void doesNotBorrowAnExtremeFromAnotherGridOrAnInconsistentForecast() {
        for (var reason : List.of("grid", "day", "low", "issue", "outage")) {
            ForecastRestTemplate rest = new ForecastRestTemplate();
            rest.missingLow = true;
            rest.badSupplement = reason;
            var point = service(rest,"2026-10-24T04:21:00Z").getDailyWeather(60,127,"서울").morning();
            assertThat(point.getTmn()).as(reason).isEqualTo("-");
            assertThat(point.getTmx()).isEqualTo("20.0");
            assertThat(point.getRangeSource()).isNull();
        }
    }

    @Test
    void lateIssueCanStartOnTheNextDayWithoutTurningTomorrowIntoToday() {
        ForecastRestTemplate rest = new ForecastRestTemplate();
        rest.onlyDate = "20261025";
        var service = service(rest, "2026-10-24T14:16:00Z");
        var today = service.getDailyWeather(60,127,"서울");
        assertThat(today.forecastDate()).isEqualTo("20261024");
        assertThat(today.getOutlook()).isEmpty();
        assertThat(today.evening().getTmp()).isEqualTo("-");
        assertThat(today.morning().getTmn()).isEqualTo("-3.0");
        assertThat(today.morning().getTmx()).isEqualTo("16.0");
        assertThat(service.getHourlyWeather(60,127,"서울",0).hours()).isEmpty();
        assertThat(service.getHourlyWeather(60,127,"서울",1).hours()).isNotEmpty();
        assertThat(service.previewMail(60,127,"서울",0,null,null).editionLabel()).startsWith("내일");
    }

    @Test
    void riskChecksCoverTheNextTwoHoursAndAlreadyActiveWarningsIndependentOfEveningLetters() {
        var rest = new ForecastRestTemplate();
        rest.snowAtSix = true;
        var service = service(rest, "2026-10-24T08:15:00Z");
        var user = com.example.WebSideProject.entity.User.builder().nx(60).ny(127).locationName("서울").build();
        var report = new com.example.WebSideProject.dto.WarningReport("ACTIVE","서울",null,null,null,List.of(
                new com.example.WebSideProject.dto.WarningReport.Alert("한파주의보","서울",true,null,null,
                        "2026-10-24T17:00+09:00","2026-10-24T17:35+09:00")));
        var safety = mock(WeatherSafetyService.class);
        when(safety.getSafetyInsight("서울", 0)).thenReturn(new SafetyInsightDto(-1, "-", -1, "-", "-", report));
        ReflectionTestUtils.setField(service, "weatherSafetyService", safety);
        var window = service.getAlertWindow(user, WeatherPeriod.EVENING);
        assertThat(window.points()).extracting(p -> p.getTime()).containsExactly("1800","1900");
        assertThat(window.points().get(0).getPty()).isEqualTo("3");
        assertThat(window.hourly().hours()).anyMatch(h -> h.time().equals("18:00") && h.precipitation().equals("눈"));
        assertThat(window.points().get(1).isRainRisk()).isFalse();
        assertThat(window.warnings()).isEqualTo("한파주의보");
        assertThat(window.points()).noneMatch(com.example.WebSideProject.dto.WeatherDto::hasWeatherWarning);
        assertThat(service.getDeliveryWeather(user, WeatherPeriod.EVENING).forecast().getTime()).isEqualTo("2100");

        rest.unavailable = true;
        var outage = service(rest, "2026-10-24T08:15:00Z");
        ReflectionTestUtils.setField(outage, "weatherSafetyService", safety);
        var remaining = outage.getAlertWindow(user, WeatherPeriod.EVENING);
        assertThat(remaining.warnings()).isEqualTo("한파주의보");
        assertThat(remaining.hourly()).isNull();
        assertThat(remaining.points().get(0).getTmp()).isEqualTo("-");
    }

    private WeatherService service(ForecastRestTemplate rest, String instant) {
        WeatherSafetyService safety = mock(WeatherSafetyService.class);
        when(safety.getSafetyInsight(anyString(), anyInt()))
                .thenReturn(new SafetyInsightDto(-1, "-", -1, "-", "-"));
        WeatherService service = new WeatherService(rest, safety,
                new ExternalApiGuard(new SimpleMeterRegistry(), Runnable::run, Duration.ofSeconds(1)), TestProviderReads.direct());
        ReflectionTestUtils.setField(service, "apiKey", "test-key");
        ReflectionTestUtils.setField(service, "baseUrl", "https://weather.example.test");
        ReflectionTestUtils.setField(service, "clock", utcClock(instant));
        return service;
    }

    private Clock utcClock(String instant) {
        return Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
    }

    private static final class ForecastRestTemplate extends RestTemplate {
        private URI lastRequest;
        private int requests;
        private boolean unavailable;
        private String onlyDate;
        private boolean missingToday;
        private boolean missingLow;
        private boolean snowAtSix;
        private String badSupplement = "";

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getForObject(URI url, Class<T> responseType) {
            lastRequest = url;
            requests++;
            if (unavailable) throw new IllegalStateException("fixture outage");
            JSONArray items = new JSONArray();
            boolean earlier = url.getQuery().contains("numOfRows=400");
            if (earlier && badSupplement.equals("outage")) throw new IllegalStateException("reference unavailable");
            if (earlier) {
                for (String field : List.of("TMN","TMX")) {
                    items.put(new JSONObject().put("baseDate", "20261024")
                            .put("baseTime", badSupplement.equals("issue") ? "0800" : "0200")
                            .put("nx", badSupplement.equals("grid") ? 61 : 60).put("ny",127)
                            .put("fcstDate", badSupplement.equals("day") ? "20261025" : "20261024")
                            .put("fcstTime", field.equals("TMN") ? "0600" : "1500")
                            .put("category",field)
                            .put("fcstValue",field.equals("TMX") ? "16.0" : badSupplement.equals("low") ? "21.0" : "-3.0"));
                }
            }
            for (int offset = 0; offset <= 2; offset++) {
                String date = LocalDate.of(2026, 10, 24).plusDays(offset)
                        .format(DateTimeFormatter.BASIC_ISO_DATE);
                if (earlier || onlyDate != null && !onlyDate.equals(date)) continue;
                if (!missingLow) items.put(new JSONObject().put("fcstDate",date).put("fcstTime","0600")
                        .put("category","TMN").put("fcstValue","7.0"));
                items.put(new JSONObject().put("fcstDate",date).put("fcstTime","1500")
                        .put("category","TMX").put("fcstValue","20.0"));
                for (String time : snowAtSix ? List.of("1800", "1900", "2100") : List.of("0900", "1200", "2100")) {
                    for (List<String> field : List.of(
                            List.of("TMP", "18"), List.of("POP", "10"), List.of("PTY", snowAtSix && time.equals("1800") ? "3" : "0"),
                            List.of("REH", "50"), List.of("WSD", "2.0"), List.of("SKY", "3")
                    )) {
                        items.put(new JSONObject().put("fcstDate", date).put("fcstTime", time)
                                .put("category", field.get(0)).put("fcstValue", missingToday && offset == 0 ? "-999" : field.get(1)));
                    }
                }
            }
            KmaForecastFixture.identify(url, items);
            return (T) new JSONObject().put("response", new JSONObject()
                    .put("header", new JSONObject().put("resultCode", "00"))
                    .put("body", new JSONObject().put("items", new JSONObject().put("item", items))))
                    .toString();
        }
    }
}
