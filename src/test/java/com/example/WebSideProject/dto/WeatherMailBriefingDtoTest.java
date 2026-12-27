package com.example.WebSideProject.dto;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class WeatherMailBriefingDtoTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-23T09:35:00Z"), ZoneOffset.UTC);

    @Test
    void usesKoreanTimeAndShowsOnlyUpcomingTimesInOrderLimitedToSix() {
        var weather = WeatherDto.builder().date("20261023").time("2100").tmp("15").build();
        List<HourlyWeatherDto.Hour> hours = IntStream.rangeClosed(0, 23)
                .mapToObj(hour -> hour(String.format("%02d:00", 23 - hour))).toList();
        Clock afternoon = Clock.fixed(Instant.parse("2026-10-23T06:35:00Z"), ZoneOffset.UTC);
        var briefing = WeatherMailBriefingDto.from(weather, hourly("2026-10-23", hours), afternoon);
        assertThat(briefing.hours()).extracting(WeatherMailBriefingDto.Hour::time)
                .containsExactly("16:00", "17:00", "18:00", "19:00", "20:00", "21:00");
        assertThat(briefing.forecastTimeLabel()).isEqualTo("21:00 예보");
        assertThat(briefing.headline()).contains("16:00~21:00", "15°C").doesNotContain("앞으로");
    }

    @Test
    void distinguishesAnIncompleteSampleAndARegionalStationFromTheFullDayAndLocalMeasurements() {
        var weather = WeatherDto.builder().date("20261023").time("2100").tmp("5")
                .tmn("-2").tmx("15").pm10Value("10").pm10Grade("1")
                .airQualityStationBasis("REGIONAL_REFERENCE").airQualityStation("시험동")
                .airQualityObservedAt("2026-10-23T18:00:00+09:00").airQualityStatus("PARTIAL").build();
        var hourly = hourly("2026-10-23", List.of(hour("19:00"),
                new HourlyWeatherDto.Hour("20:00",null,10,"없음",60,2.4,"맑음"),
                new HourlyWeatherDto.Hour("21:00",5,10,"없음",60,2.4,"맑음")));
        var briefing = WeatherMailBriefingDto.from(weather, hourly, CLOCK);
        assertThat(briefing.headline()).contains("19:00~21:00", "확인된 2개 시각", "5°C~15°C");
        assertThat(briefing.temperatureSummary()).contains("최저 -2°", "최고 15°");
        assertThat(briefing.airQualitySummary()).contains("시·도 참고 관측", "초미세 자료 없음");
        assertThat(briefing.details()).anyMatch(detail -> detail.text().contains("시험동 측정소")
                && detail.text().contains("같은 시·도"));
    }

    @Test
    void missingPollutantsStillCarryStationAndTimeInTheLetter() {
        var weather = WeatherDto.builder().date("20261023").time("2100").tmp("5")
                .airQualityStationBasis("DISTRICT_MATCH").airQualityStation("노은동").airQualityStationArea("대전 유성구")
                .airQualityObservedAt("2026-10-23T18:00:00+09:00").airQualityStatus("PARTIAL").build();
        var briefing = WeatherMailBriefingDto.from(weather, hourly("2026-10-23", List.of()), CLOCK);
        assertThat(briefing.details()).anyMatch(detail -> detail.text().contains("대전 유성구 노은동 측정소")
                && detail.text().contains("18:00") && detail.text().contains("같은 시군구"));
        assertThat(briefing.airQualitySummary()).doesNotContain("좋음");
        assertThat(weather.toBuilder().airQualityStation("강남구").airQualityStationArea("서울 강남구")
                .build().getAirQualityStationLabel()).isEqualTo("서울 강남구 측정소");
    }

    @Test
    void keepsTheBulletinIssueDistinctFromTheIndividualActivationInTheEmail() {
        String previous = "2026-10-22T11:00+09:00";
        String start = "2026-10-22T21:00+09:00";
        String latest = "2026-10-23T07:00+09:00";
        var report = new WarningReport("ACTIVE", "서울 종로구", latest, latest, latest, List.of(
                new WarningReport.Alert("한파주의보", "서울(서울동남권 제외)", true, previous, start, start, null),
                new WarningReport.Alert("강풍주의보", "서울", true, null, null, latest, null)));
        var weather = WeatherDto.builder().date("20261023").time("2100").tmp("-10")
                .warningReport(report).build();
        var letter = WeatherMailBriefingDto.from(weather, null, CLOCK);
        assertThat(letter.details().get(0).text()).startsWith("서울 종로구 · 발표 10월 22일 11:00 KST · 발효 10월 22일 21:00 KST")
                .contains("현황 기준 10월 23일 07:00", "발표 구역 서울(서울동남권 제외)");
        assertThat(letter.details().get(1).text()).contains("발표·발효 미확인", "현황 발표 10월 23일 07:00")
                .doesNotContain("발효 10월 23일");
    }

    @Test
    void excludesTheElapsedHourButKeepsAnExactlyMatchingForecastMinute() {
        WeatherDto weather = WeatherDto.builder().date("20261023").build();
        var hourly = hourly("2026-10-23", List.of(hour("18:00"), hour("18:45"), hour("19:00")));
        Clock at1845 = Clock.fixed(Instant.parse("2026-10-23T09:45:35Z"), ZoneOffset.UTC);
        var briefing = WeatherMailBriefingDto.from(weather, hourly, at1845);
        assertThat(briefing.hours()).extracting(WeatherMailBriefingDto.Hour::time).containsExactly("18:45", "19:00");
    }

    @Test
    void preparesForLaterSnowWithoutDescribingTheFirstHourAsSnowy() {
        var clear = WeatherDto.builder().date("20261024").time("0900").tmp("3")
                .pty("0").sky("1").pop("10").wsd("1").reh("40").build();
        var forecast = hourly("2026-10-24", List.of(
                new HourlyWeatherDto.Hour("09:00", 3, 10, "없음", 40, 1.0, "맑음"),
                new HourlyWeatherDto.Hour("18:00", 1, 30, "눈", 80, 2.5, "흐림")));
        var letter = WeatherMailBriefingDto.from(clear, forecast, CLOCK);
        assertThat(letter.condition()).isEqualTo("맑음").isEqualTo(letter.hours().get(0).condition());
        assertThat(letter.temperature()).isEqualTo("3°C");
        assertThat(letter.hourlyNotice()).doesNotContain("달라");
        assertThat(letter.precipitationSummary()).contains("18:00 눈");
        assertThat(letter.hours().get(1).condition()).isEqualTo("흐림 · 눈");
        assertThat(letter.details()).anyMatch(d -> d.label().contains("옷차림")
                && d.text().contains("방수화") && d.text().contains("우산"));
    }

    @Test
    void comparesFullKoreanDateAtMidnightInsteadOfOnlyTheClockHour() {
        Clock afterMidnight = Clock.fixed(Instant.parse("2026-10-23T15:05:00Z"), ZoneOffset.UTC);
        WeatherDto yesterday = WeatherDto.builder().date("20261023").build();
        var briefing = WeatherMailBriefingDto.from(yesterday, hourly("2026-10-23", List.of(hour("23:00"))), afterMidnight);
        assertThat(briefing.hours()).isEmpty();
        assertThat(briefing.hourlyNotice()).contains("지난 날짜");
        assertThat(WeatherMailBriefingDto.hourlyDayOffset(yesterday, afterMidnight)).isEqualTo(-1);
        assertThat(WeatherMailBriefingDto.hourlyDayOffset(WeatherDto.builder().date("20261024").build(), afterMidnight)).isZero();
    }

    @Test
    void neverCombinesWeatherForOneDateWithAnotherDatesHourlyMeasurements() {
        WeatherDto tomorrow = WeatherDto.builder().date("20261024").build();
        var briefing = WeatherMailBriefingDto.from(tomorrow, hourly("2026-10-23", List.of(hour("22:00"))), CLOCK);
        assertThat(briefing.hours()).isEmpty();
        assertThat(WeatherMailBriefingDto.hourlyDayOffset(tomorrow, CLOCK)).isEqualTo(1);
    }

    @Test
    void keepsMissingMeasurementsMissingRatherThanTurningThemIntoGoodWeather() {
        WeatherDto missing = WeatherDto.builder().date("20261023").build();
        var source = new HourlyWeatherDto.Hour("19:00", null, null, "자료 없음", null, null, "자료 없음");
        var briefing = WeatherMailBriefingDto.from(missing, hourly("2026-10-23", List.of(source)), CLOCK);
        assertThat(briefing.temperature()).isEqualTo("자료 없음");
        assertThat(briefing.precipitationSummary()).isEqualTo("자료 없음");
        assertThat(briefing.condition()).isEqualTo("자료 없음");
        assertThat(briefing.isHourlyDataAvailable()).isFalse();
        assertThat(briefing.highlights()).noneMatch(detail -> detail.label().contains("옷차림"));
        assertThat(briefing.hours().get(0).temperature()).isEqualTo("자료 없음");
        assertThat(briefing.hours().get(0).precipitation()).isEqualTo("자료 없음");
        assertThat(briefing.plainText("강남역", "https://weather.coders.kr", "https://weather.coders.kr/stop"))
                .doesNotContain("20°C", "0%", "맑음", "외출 100", "내일은");
    }

    @Test
    void rainHeadlineAndProbabilityOnlyUseRelevantUpcomingHours() {
        WeatherDto weather = WeatherDto.builder().date("20261023").pty("0").pop("10").tmp("15").build();
        var oldRain = new HourlyWeatherDto.Hour("09:00", 12, 100, "비", 90, 2.4, "흐림");
        var futureRain = new HourlyWeatherDto.Hour("20:00", 14, 70, "비", 90, 2.4, "흐림");
        var briefing = WeatherMailBriefingDto.from(weather, hourly("2026-10-23", List.of(oldRain, futureRain)), CLOCK);
        assertThat(briefing.headline()).startsWith("20시");
        assertThat(briefing.precipitationSummary()).contains("70%").doesNotContain("100%");
    }

    @Test
    void lateDeliveryDoesNotTurnAPastPeriodsRainIntoUpcomingUmbrellaAdvice() {
        Clock night = Clock.fixed(Instant.parse("2026-10-23T13:35:00Z"), ZoneOffset.UTC);
        WeatherDto morningRain = WeatherDto.builder().date("20261023").time("0900")
                .pty("1").sky("4").pop("90").tmp("12").build();
        var briefing = WeatherMailBriefingDto.from(morningRain,
                hourly("2026-10-23", List.of(hour("23:00"))), night);
        assertThat(briefing.headline()).contains("15°C").doesNotContain("우산", "비나 눈");
        assertThat(briefing.precipitationSummary()).contains("10%").doesNotContain("90%");
        assertThat(briefing.forecastTimeLabel()).isEqualTo("09:00 예보");
        assertThat(briefing.displayTimeLabel()).isEqualTo("지난 09:00 예보");
        assertThat(briefing.plainText("강남역", "/", "/stop")).doesNotContain("우산", "방수 운동화", "방수 겉옷");
        assertThat(briefing.highlights()).noneMatch(item -> item.highlight().contains("우산"));

        var withoutHourly = WeatherMailBriefingDto.from(morningRain, null, night);
        assertThat(withoutHourly.headline()).contains("지난 시각").doesNotContain("우산");
        assertThat(withoutHourly.precipitationSummary()).isEqualTo("90% · 선택 시각 기준");
        assertThat(withoutHourly.highlights()).noneMatch(detail -> detail.label().contains("옷차림"));
        assertThat(withoutHourly.plainText("강남역", "/", "/stop")).doesNotContain("우산", "방수 운동화");
    }

    @Test
    void marksAPastForecastOnlyAfterItsKoreanMinute() {
        var point = WeatherDto.builder().date("20261024").time("0000").tmp("-3").build();
        Clock at = Clock.fixed(Instant.parse("2026-10-23T15:00:59Z"), ZoneOffset.UTC);
        Clock later = Clock.offset(at, java.time.Duration.ofSeconds(1));
        assertThat(WeatherMailBriefingDto.from(point, null, at).displayTimeLabel()).isEqualTo("00:00 예보");
        var late = WeatherMailBriefingDto.from(point, null, later);
        assertThat(late.displayTimeLabel()).isEqualTo("지난 00:00 예보");
        assertThat(late.plainText("대전", "/", null)).contains("지난 00:00 예보");
        assertThat(WeatherMailBriefingDto.from(point.toBuilder().time(null).build(), null, later).displayTimeLabel())
                .isEqualTo("예보 시각 확인 필요");
    }

    @Test
    void upcomingSelectedForecastKeepsItsExactRainTimeAndTomorrowLabels() {
        WeatherDto tomorrow = WeatherDto.builder().date("20261024").time("0900")
                .pty("1").sky("4").pop("90").tmp("12").build();
        var briefing = WeatherMailBriefingDto.from(tomorrow, null, CLOCK);
        assertThat(briefing.editionLabel()).isEqualTo("내일의 날씨 편지");
        assertThat(briefing.summaryLabel()).isEqualTo("내일의 핵심");
        assertThat(briefing.headline()).isEqualTo("9시 비 예보가 있어요.");
        assertThat(briefing.plainText("강남역", "https://weather.coders.kr", "https://weather.coders.kr/stop"))
                .contains("내일의 핵심").doesNotContain("오늘의 핵심");

        var warning = WeatherMailBriefingDto.from(tomorrow.toBuilder().weatherWarningTitle("호우주의보").build(), null, CLOCK);
        assertThat(warning.headline()).isEqualTo("기상특보를 먼저 확인해 주세요.");
    }

    @Test
    void showsPartialAirQualityAndConvertsSourceTimesToKoreanTime() {
        WeatherDto weather = WeatherDto.builder().date("20261023").pm10Grade("3")
                .forecastIssuedAt("2026-10-23T02:00:00Z").dataFetchedAt("2026-10-23T18:00:00+09:00").build();
        var briefing = WeatherMailBriefingDto.from(weather, null, CLOCK);
        assertThat(briefing.airQualitySummary()).isEqualTo("미세 나쁨 · 초미세 자료 없음");
        assertThat(briefing.issuedAtLabel()).isEqualTo("10월 23일 11:00 KST");
        assertThat(briefing.fetchedAtLabel()).isEqualTo("10월 23일 18:00 KST");
    }

    @Test
    void omitsMalformedHourlyTimesAndRejectsUnsupportedRequestDates() {
        WeatherDto weather = WeatherDto.builder().date("20261023").build();
        var briefing = WeatherMailBriefingDto.from(weather,
                hourly("2026-10-23", List.of(hour("not-a-time"), hour("24:99"), hour("19:00"))), CLOCK);
        assertThat(briefing.hours()).extracting(WeatherMailBriefingDto.Hour::time).containsExactly("19:00");
        assertThat(WeatherMailBriefingDto.hourlyDayOffset(WeatherDto.builder().date("invalid").build(), CLOCK)).isEqualTo(-1);
        assertThat(WeatherMailBriefingDto.hourlyDayOffset(WeatherDto.builder().date("20261026").build(), CLOCK)).isEqualTo(-1);
    }

    @Test
    void snowAndSkyUseTheSameConditionAcrossSummaryHourAndBothMailParts() {
        var point = WeatherDto.builder().date("20261024").time("1800").sky("4").pty("3").tmp("-2")
                .pop("30").reh("80").wsd("1").airQualityStatus("UNKNOWN_TIME").pm10Grade("1").build();
        var snow = new HourlyWeatherDto.Hour("18:00", -2, 30, "눈", 80, 1.0, "흐림");
        var letter = WeatherMailBriefingDto.from(point, hourly("2026-10-24", List.of(snow)), CLOCK);
        assertThat(letter.condition()).isEqualTo("흐림 · 눈").isEqualTo(point.getCondition());
        assertThat(letter.hours().get(0).condition()).isEqualTo(point.getCondition());
        assertThat(letter.precipitationSummary()).contains("18:00 눈 예보");
        assertThat(letter.airQualitySummary()).contains("미확인").doesNotContain("좋음");
        assertThat(letter.plainText("대전 유성구", "/", "/stop")).contains("흐림 · 눈", "기상청 특보");
    }

    private HourlyWeatherDto.Hour hour(String time) { return new HourlyWeatherDto.Hour(time, 15, 10, "없음", 60, 2.4, "구름 많음"); }
    private HourlyWeatherDto hourly(String date, List<HourlyWeatherDto.Hour> hours) {
        return new HourlyWeatherDto("강남역", date, "", "", 12, 21, 10, hours, null);
    }
    @Test
    void avoidsMixingDifferentForecastIssuesWhenNewDataArrivesDuringDelivery() {
        var point = WeatherDto.builder().date("20261024").time("1800").tmp("16").pty("0").pop("10")
                .forecastIssuedAt("2026-10-23T02:00+09:00").build();
        var timed = new HourlyWeatherDto.Hour("18:00", 12, 80, "비", 80, 2.0, "흐림");
        java.util.function.Function<String, WeatherMailBriefingDto> letter = issue -> WeatherMailBriefingDto.from(point,
                new HourlyWeatherDto("강남역", "2026-10-24", "", "", 12, 21, 80, List.of(timed),
                        new ForecastProvenanceDto("기상청", "", issue, null, 0, "", "", 100, false, "")), CLOCK);
        var different = letter.apply("2026-10-23T05:00:00+09:00");
        assertThat(different.hours()).isEmpty();
        assertThat(different.hourlyNotice()).contains("발표 시각이 바뀌었거나");
        assertThat(different.precipitationSummary()).contains("10%").doesNotContain("80%");
        assertThat(letter.apply("2026-10-22T17:00:00Z").hours()).hasSize(1);
        assertThat(letter.apply("2026-10-23T02:00+09:00").hours()).hasSize(1);
        assertThat(letter.apply("2026-10-23T02:00:00+09:00").hours()).hasSize(1);
    }

    @Test
    void editsTheSameHourOnlyOnceIncludingSnowGearAndPreservesTheOriginalForecast() {
        var forecast = WeatherDto.builder().date("20261024").time("1800").sky("1").pty("0").tmp("17")
                .pop("10").reh("50").wsd("1.0").forecastIssuedAt("2026-10-23T11:00+09:00").build();
        var snow = new HourlyWeatherDto.Hour("18:00", -8, 70, "눈", 80, 9.0, "흐림");
        var source = new ForecastProvenanceDto("기상청", "", "2026-10-23T02:00:00Z", null, 0, "", "", 100, false, "");
        var hourly = new HourlyWeatherDto("대전", "2026-10-24", "", "", -8, 17, 70, List.of(snow), source);
        var letter = WeatherMailBriefingDto.from(forecast, hourly, CLOCK);
        assertThat(letter.condition()).isEqualTo("흐림 · 눈").isEqualTo(letter.hours().get(0).condition());
        assertThat(letter.temperature()).isEqualTo("-8°C").isEqualTo(letter.hours().get(0).temperature());
        assertThat(letter.plainText("대전", "/", "/stop")).contains("두꺼운 패딩", "방수 겉옷", "방수화", "시간별 예보를 기준")
                .doesNotContain("17°C", "맑음", "가벼운 재킷");
        assertThat(forecast.getTmp()).isEqualTo("17");
        assertThat(forecast.getCondition()).isEqualTo("맑음");
    }

    @Test
    void cannotOverrideFreshDataWithStaleHoursOrAnUnknownIssue() {
        var forecast = WeatherDto.builder().date("20261024").time("1800").tmp("2")
                .forecastIssuedAt("2026-10-23T11:00+09:00").build();
        var source = new ForecastProvenanceDto("기상청", "", "2026-10-23T02:00Z", null, 0, "", "", 100, true, "");
        for (var metadata : java.util.Arrays.asList(source, null)) {
            var hourly = new HourlyWeatherDto("서울", "2026-10-24", "", "", 0, 15, 10, List.of(hour("18:00")), metadata);
            var letter = WeatherMailBriefingDto.from(forecast, hourly, CLOCK);
            assertThat(letter.temperature()).isEqualTo("2°C");
            assertThat(letter.hours()).isEmpty();
            assertThat(letter.hourlyNotice()).contains("제외");
        }
    }

    @Test
    void aWindyRainHourChangesThePackingEvenWhenFirstRainIsCalm() {
        var first = WeatherDto.builder().date("20261024").time("0900").tmp("18")
                .sky("4").pty("1").pop("60").reh("70").wsd("2").build();
        var forecast = hourly("2026-10-24", List.of(
                new HourlyWeatherDto.Hour("09:00", 18, 60, "비", 70, 2.0, "흐림"),
                new HourlyWeatherDto.Hour("18:00", 17, 90, "비", 85, 9.0, "흐림")));
        var letter = WeatherMailBriefingDto.from(first, forecast, CLOCK);
        assertThat(letter.precipitationSummary()).contains("09:00 비", "90%");
        assertThat(letter.details()).anyMatch(d -> d.label().contains("옷차림")
                && d.text().contains("방수 겉옷") && !d.text().contains("우산"));
    }
}
