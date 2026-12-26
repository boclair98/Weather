package com.example.WebSideProject.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WeatherSafetyServiceTest {

    private final WeatherSafetyService service = new WeatherSafetyService(new RestTemplate(), TestProviderReads.direct());

    @Test
    void parsesMaximumUvForRequestedDate() {
        String response = """
                {"response":{"body":{"items":{"item":[{
                  "date":"2026080915","h0":"4","h3":"1","h6":"0",
                  "h9":"0","h12":"0","h15":"1","h18":"7","h21":"8","h24":"5"
                }]}}}}
                """;

        assertThat(service.parseUvIndex(response, LocalDate.of(2026, 8, 10))).isEqualTo(8);
    }

    @Test
    void sharesTheUvSourceAcrossAllThreeDaysWithoutApplyingNoonValuesToNight() {
        RestTemplate rest = mock(RestTemplate.class);
        when(rest.getForObject(any(URI.class), eq(String.class))).thenReturn("""
                {"response":{"body":{"items":{"item":[{
                    "date":"2026122700","h0":"0","h12":"11","h21":"0","h36":"6"
                }]}}}}
                """);
        var safety = new WeatherSafetyService(rest, TestProviderReads.direct());
        ReflectionTestUtils.setField(safety, "clock", Clock.fixed(Instant.parse("2026-12-26T15:03:00Z"), ZoneOffset.UTC));
        ReflectionTestUtils.setField(safety, "uvApiKey", "test-key");
        ReflectionTestUtils.setField(safety, "pollenApiKey", "test-key");
        ReflectionTestUtils.setField(safety, "uvBaseUrl", "https://weather.example.test/uv");
        var day = safety.getSafetyInsight("서울 중구", 0);
        var date = LocalDate.of(2026,12,27);
        assertThat(day.uvAt(date.atTime(12, 15))).isEqualTo(11);
        assertThat(day.uvAt(date.atTime(21, 0))).isZero();
        assertThat(day.uvAt(date.atTime(19, 0))).isEqualTo(-1);
        assertThat(safety.getSafetyInsight("서울 중구", 1).uvIndex()).isEqualTo(6);
        assertThat(safety.getSafetyInsight("서울 중구", 2).uvIndex()).isEqualTo(-1);
        verify(rest, times(1)).getForObject(any(URI.class), eq(String.class));
    }

    @Test
    void firstPageDoesNotWaitForTheNetworkAndSharesOnlyTheRawNationalSnapshot() {
        var queued = new java.util.ArrayDeque<Runnable>();
        var rest = mock(RestTemplate.class);
        var safety = new WeatherSafetyService(rest, new ProviderReads(queued::add, java.time.Duration.ofSeconds(15)));
        var before = Clock.fixed(Instant.parse("2026-12-27T01:59:59Z"), ZoneOffset.UTC);
        ReflectionTestUtils.setField(safety, "clock", before);
        ReflectionTestUtils.setField(safety, "warningApiKey", "test-only");
        when(rest.getForObject(any(URI.class), eq(String.class))).thenReturn("""
                {"response":{"header":{"resultCode":"00"},"body":{"pageNo":1,"totalCount":2,"items":{"item":[
                {"tmFc":"202612270800","t5":"202612270800","t6":"없음"},
                {"tmFc":"202612270900","t5":"202612271100","t6":"o 한파주의보 : 대전"}
                ]}}}}
                """);

        safety.prefetchBulletins();
        safety.prefetchBulletins();
        org.mockito.Mockito.verifyNoInteractions(rest);
        assertThat(queued).hasSize(1);
        queued.remove().run();
        var start = safety.getWarnings("대전 유성구");
        assertThat(start.status()).isEqualTo("SCHEDULED");
        assertThat(safety.getWarnings("대전 유성구")).isSameAs(start);
        assertThat(safety.getWarnings("서울 강남구").status()).isEqualTo("NONE");
        ReflectionTestUtils.setField(safety, "clock", Clock.offset(before, java.time.Duration.ofSeconds(1)));
        assertThat(safety.getWarnings("대전 유성구").status()).isEqualTo("ACTIVE");
        verify(rest, times(1)).getForObject(any(URI.class), eq(String.class));
    }

    @Test
    void failureOfTheFirstReadDoesNotSuppressExplicitRequestsOrTurnIntoAllClear() {
        var rest = mock(RestTemplate.class);
        var safety = new WeatherSafetyService(rest, TestProviderReads.direct());
        ReflectionTestUtils.setField(safety, "clock", Clock.fixed(Instant.parse("2026-12-27T02:00:00Z"), ZoneOffset.UTC));
        safety.prefetchBulletins();
        org.mockito.Mockito.verifyNoInteractions(rest);
        ReflectionTestUtils.setField(safety, "warningApiKey", "test-only");
        when(rest.getForObject(any(URI.class), eq(String.class))).thenThrow(new IllegalStateException())
                .thenReturn("", """
                {"response":{"header":{"resultCode":"00"},"body":{"pageNo":1,"totalCount":1,"items":{"item":[
                {"tmFc":"202612270900","t5":"202612270900","t6":"o 한파주의보 : 대전"}
                ]}}}}
                """);
        safety.prefetchBulletins();
        safety.prefetchBulletins();
        verify(rest, times(1)).getForObject(any(URI.class), eq(String.class));
        assertThat(safety.getWarnings("대전 유성구").status()).isEqualTo("UNAVAILABLE");
        assertThat(safety.getWarnings("대전 유성구").status()).isEqualTo("ACTIVE");
        verify(rest, times(3)).getForObject(any(URI.class), eq(String.class));
    }

    @Test
    void warningPagesMustBeCompleteAndConsistentBeforeTheyCanBeReused() {
        RestTemplate rest = mock(RestTemplate.class);
        WeatherSafetyService safety = new WeatherSafetyService(rest, TestProviderReads.direct());
        ReflectionTestUtils.setField(safety, "clock", Clock.fixed(Instant.parse("2026-12-27T02:00:00Z"), ZoneOffset.UTC));
        ReflectionTestUtils.setField(safety, "warningApiKey", "test-only");
        ReflectionTestUtils.setField(safety, "warningBaseUrl", "https://weather.example.test/warning");
        String first = """
                {"response":{"header":{"resultCode":"00"},"body":{"pageNo":1,"totalCount":2,"items":{"item":[
                {"tmFc":"202612270800","t5":"202612270800","t6":"없음"}]}}}}
                """;
        String last = """
                {"response":{"header":{"resultCode":"00"},"body":{"pageNo":2,"totalCount":2,"items":{"item":[
                {"tmFc":"202612270900","t5":"202612270900","t6":"o 한파주의보 : 대전"}]}}}}
                """;
        when(rest.getForObject(any(URI.class), eq(String.class))).thenReturn(first,first,first,last);
        assertThat(safety.getWarnings("대전 유성구").status()).isEqualTo("UNAVAILABLE");
        assertThat(safety.getWarnings("대전 유성구").status()).isEqualTo("ACTIVE");
        assertThat(safety.getWarnings("서울 강남구").status()).isEqualTo("NONE");
        var requests = ArgumentCaptor.forClass(URI.class);
        verify(rest, times(4)).getForObject(requests.capture(),eq(String.class));
        assertThat(requests.getAllValues().get(3).getQuery()).contains("pageNo=2");
    }

    @Test
    void aPartialPageWithoutValidCountsNeverBecomesACachedAllClear() {
        var rest = mock(RestTemplate.class);
        var safety = new WeatherSafetyService(rest, TestProviderReads.direct());
        ReflectionTestUtils.setField(safety, "clock", Clock.fixed(Instant.parse("2026-12-27T02:00:00Z"), ZoneOffset.UTC));
        ReflectionTestUtils.setField(safety, "warningApiKey", "test-only");
        String envelope = """
                {"response":{"header":{"resultCode":"00"},"body":{%s"items":{"item":[
                {"tmFc":"202612270800","t5":"202612270800","t6":"없음"}]}}}}
                """;
        when(rest.getForObject(any(URI.class), eq(String.class))).thenReturn(
                envelope.formatted("\"pageNo\":1,"),
                envelope.formatted("\"totalCount\":1,"),
                envelope.formatted("\"pageNo\":1.5,\"totalCount\":1,"),
                envelope.formatted("\"pageNo\":1,\"totalCount\":\"unknown\","),
                envelope.formatted("\"pageNo\":\"1\",\"totalCount\":\"1\","));
        for (int i=0; i<4; i++) assertThat(safety.getWarnings("대전 유성구").status()).isEqualTo("UNAVAILABLE");
        assertThat(safety.getWarnings("대전 유성구").status()).isEqualTo("NONE");
        assertThat(safety.getWarnings("서울 종로구").status()).isEqualTo("NONE");
        verify(rest, times(5)).getForObject(any(URI.class),eq(String.class));
    }

    @Test
    void parsesPollenAndRegionalWarning() {
        String pollen = """
                {"response":{"body":{"items":{"item":[{
                  "today":"0","tomorrow":"2","dayaftertomorrow":"3"
                }]}}}}
                """;

        assertThat(service.parsePollen(pollen, 1, "잡초류").level()).isEqualTo(2);
    }

    @Test
    void usesKoreanDateHourAndPollenSeasonAtTheUtcMonthBoundary() {
        RestTemplate rest = mock(RestTemplate.class);
        when(rest.getForObject(any(URI.class), eq(String.class))).thenReturn("""
                {"response":{"body":{"items":{"item":[{
                  "date":"2026030100","h0":"2","today":"1","t6":"o 강풍주의보 : 서울"
                }]}}}}
                """);
        WeatherSafetyService safety = new WeatherSafetyService(rest, TestProviderReads.direct());
        ReflectionTestUtils.setField(safety, "clock",
                Clock.fixed(Instant.parse("2026-02-28T15:05:00Z"), ZoneOffset.UTC));
        ReflectionTestUtils.setField(safety, "uvApiKey", "test-key");
        ReflectionTestUtils.setField(safety, "pollenApiKey", "test-key");
        ReflectionTestUtils.setField(safety, "warningApiKey", "test-key");
        ReflectionTestUtils.setField(safety, "uvBaseUrl", "https://weather.example.test/uv");
        ReflectionTestUtils.setField(safety, "pollenBaseUrl", "https://weather.example.test/pollen");
        ReflectionTestUtils.setField(safety, "warningBaseUrl", "https://weather.example.test/warning");

        safety.getSafetyInsight("서울", 0);

        ArgumentCaptor<URI> requests = ArgumentCaptor.forClass(URI.class);
        verify(rest, times(4)).getForObject(requests.capture(), eq(String.class));
        assertThat(requests.getAllValues().get(0).getQuery()).contains("time=2026030100");
        assertThat(requests.getAllValues().get(1).getPath()).endsWith("/getOakPollenRiskIdxV3");
        assertThat(requests.getAllValues().get(1).getQuery()).contains("time=2026030100");
        assertThat(requests.getAllValues().get(2).getPath()).endsWith("/getPinePollenRiskIdxV3");
        assertThat(requests.getAllValues().get(3).getQuery())
                .contains("fromTmFc=20260223", "toTmFc=20260301");
    }
}
