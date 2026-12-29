package com.example.WebSideProject.service;

import com.example.WebSideProject.dto.WarningReport;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WarningBulletinsTest {
    private static final LocalDateTime NOW = LocalDateTime.parse("2026-12-27T00:30");

    @Test
    void distinguishesDistrictAndProvinceFromSimilarlyNamedPlaces() {
        String areas = "o 한파주의보 : 경기도(광주, 수원), 서울(동북권), 대전\r\no 강풍경보 : 대구, 제주도";
        JSONObject snapshot = row("202612261100", "202612262100", areas);
        assertThat(report("어은동 · 대전 유성구", snapshot).status()).isEqualTo("ACTIVE");
        assertThat(report("경기 광주시", snapshot).status()).isEqualTo("ACTIVE");
        assertThat(report("서울 도봉구", snapshot).status()).isEqualTo("ACTIVE");
        for (String other : List.of("부산 해운대구", "서울 강남구", "광주광역시 중구", "경기 성남시")) {
            assertThat(report(other, snapshot).status()).isEqualTo("NONE");
        }
        assertThat(report("·", snapshot).status()).isEqualTo("UNKNOWN_REGION");
        assertThat(report("서울 강남구 ·", snapshot).status()).isEqualTo("UNKNOWN_REGION");
        assertThat(report("현재 위치", snapshot).status()).isEqualTo("UNKNOWN_REGION");
        assertThat(report("경기", snapshot).status()).isEqualTo("CHECK_AREA");
    }

    @Test
    void distinguishesPublishedWarningDivisionsFromTheirSiblings() {
        for (var entry : List.of(
                List.of("부산(부산동부)", "부산광역시 해운대구", "부산 금정구"),
                List.of("서울동남권", "서울특별시 강남구", "서울 마포구"),
                List.of("울산(울산서부)", "울산 울주군", "울산 중구"),
                List.of("세종(세종북부)", "세종특별자치시 조치원읍", "세종 반곡동"),
                List.of("대구(대구중부)", "대구 중구", "대구 달성군 다사읍"),
                List.of("대구(달성북부)", "대구광역시 달성군 다사읍", "대구 달성군 구지면"),
                List.of("인천(인천영종)", "인천 중구 운서동", "인천 부평구"),
                List.of("인천(인천북부)", "인천광역시 검단구", "인천 제물포구"),
                List.of("인천(인천북부)", "인천 서해구", "인천 영종구"),
                List.of("인천(인천영종)", "인천 영종구", "인천 제물포구"),
                List.of("인천(인천남부)", "인천 제물포구", "인천 서해구"),
                List.of("전남광주통합시(광주동부)", "광주광역시 서구", "광주 광산구"),
                List.of("전남광주통합시(광주서부)", "전남광주통합특별시 광산구", "경기 광주시"),
                List.of("경기도(용인서북부)", "경기 용인시 수지구 성복동", "경기 용인시 처인구 이동읍"),
                List.of("경기도(파주남부)", "경기도 파주시 와동동", "경기 파주시 파평면"),
                List.of("충청남도(홍성서부)", "충남 홍성군 갈산면", "충남 홍성군 금마면"))) {
            var snapshot = row("202612261100", "202612262100", "o 한파주의보 : " + entry.get(0));
            assertThat(report(entry.get(1), snapshot).status()).as(entry.toString()).isEqualTo("ACTIVE");
            assertThat(report(entry.get(2), snapshot).status()).as(entry.toString()).isEqualTo("NONE");
            assertThat(report("대전 유성구", snapshot).status()).as(entry.toString()).isEqualTo("NONE");
        }
        var opaque = row("202612261100", "202612262100", "o 대설주의보 : 부산(부산신설권역), 경기도(용인동북부), 세종(세종남부)");
        for (String location : List.of("부산 해운대구", "경기 용인시", "세종특별자치시")) {
            assertThat(report(location, opaque).status()).as(location).isEqualTo("CHECK_AREA");
        }
    }

    @Test
    void treatsIslandGroupsAndNestedExclusionsAsDistinctAreas() {
        var west = row("202612261100", "202612262100", "o 강풍주의보 : 서해5도(연평도.우도)");
        for (String location : List.of("인천 옹진군 연평면", "인천 강화군 서도면 우도")) {
            assertThat(report(location, west).status()).isEqualTo("ACTIVE");
        }
        for (String location : List.of("인천 옹진군", "인천 강화군", "인천 강화군 서도면")) {
            assertThat(report(location, west).status()).isEqualTo("CHECK_AREA");
        }
        for (String location : List.of("인천 옹진군 백령면", "인천 부평구", "제주 제주시 우도면", "인천 옹진군 영흥면")) {
            assertThat(report(location, west).status()).isEqualTo("NONE");
        }
        var remaining = row("202612261100", "202612262100", "o 강풍주의보 : 인천(옹진(서해5도 제외))");
        assertThat(report("인천 옹진군 연평면", remaining).status()).isEqualTo("NONE");
        assertThat(report("인천 옹진군 영흥면", remaining).status()).isEqualTo("ACTIVE");
        var nested = row("202612261100", "202612262100",
                "o 강풍주의보 : 전북자치도(부안위도면, 군산옥도면(어청도 제외), 군산어청도 제외), 남해서부앞바다");
        assertThat(report("전북특별자치도 전주시 완산구", nested).status()).isEqualTo("ACTIVE");
        assertThat(report("전북 부안군 위도면", nested).status()).isEqualTo("NONE");
        assertThat(report("전북 부안군", nested).status()).isEqualTo("CHECK_AREA");
        assertThat(report("전북 군산시 옥도면 어청도리", nested).status()).isEqualTo("NONE");
        assertThat(report("전북 군산시", nested).status()).isEqualTo("CHECK_AREA");
        assertThat(report("전남 여수시", nested).status()).isEqualTo("NONE");
    }

    @Test
    void aMainlandIncheonCountyWarningDoesNotCoverTheSeparateWestIslandsZone() {
        var mainland = row("202612261100", "202612262100", "o 강풍주의보 : 인천(옹진, 강화, 인천영종)");
        var exceptYeongjong = row("202612261100", "202612262100", "o 강풍주의보 : 인천(인천영종 제외)");
        for (var bulletin : List.of(mainland, exceptYeongjong)) {
            for (String island : List.of("인천 옹진군 연평면", "인천 옹진군 백령면", "인천 강화군 서도면 우도")) {
                assertThat(report(island, bulletin).status()).as(island).isEqualTo("NONE");
            }
            for (String county : List.of("인천 옹진군", "인천 강화군", "인천 강화군 서도면")) {
                assertThat(report(county, bulletin).status()).as(county).isEqualTo("CHECK_AREA");
            }
            assertThat(report("인천 옹진군 영흥면", bulletin).status()).isEqualTo("ACTIVE");
            assertThat(report("인천 강화군 강화읍", bulletin).status()).isEqualTo("ACTIVE");
        }
        assertThat(report("인천 중구 운서동", exceptYeongjong).status()).isEqualTo("NONE");
    }

    @Test
    void aLaterNoticeAboutAnotherAreaDoesNotCancelAnExplicitFutureWarning() {
        var scheduled = row("202612261200", "202612261800", "o 한파주의보 : 대전")
                .put("t1", "한파주의보 발표").put("t2", "대전").put("t3", "202612261800");
        var current = row("202612261400", "202612261400", "o 강풍주의보 : 부산");
        var now = LocalDateTime.parse("2026-12-26T15:00");
        var warning = reportAt(now,"대전 유성구", scheduled, current);
        assertThat(warning.status()).isEqualTo("SCHEDULED");
        assertThat(warning.titlesAt(now.plusHours(3),now.plusHours(4))).isEqualTo("한파주의보");
        assertThat(warning.titlesAt(now,now.plusHours(2))).isEqualTo("-");
        var busan = reportAt(now,"부산 해운대구", scheduled, current);
        assertThat(busan.titlesAt(now.plusHours(3), now.plusHours(4))).isEqualTo("강풍주의보");
        assertThat(reportAt(now.plusHours(4),"부산 해운대구", current, scheduled).status()).isEqualTo("ACTIVE");
        assertThat(reportAt(now.plusHours(4),"대전 유성구", current, scheduled).status()).isEqualTo("ACTIVE");
        var ambiguous = row("202612261200", "202612261800", "o 한파주의보 : 대전");
        assertThat(reportAt(now, "대전 유성구", ambiguous, current).status()).isEqualTo("UNAVAILABLE");
        var cancelled = row("202612261430","202612261430","o 강풍주의보 : 부산")
                .put("t1","한파주의보 취소").put("t2","대전").put("t3","202612261430");
        assertThat(reportAt(now,"대전 유성구", scheduled, current, cancelled).status()).isEqualTo("NONE");
    }

    @Test
    void retainsPreviousDayWarningsUntilTheReleaseAndDoesNotInventStartTimes() {
        JSONObject start = row("202612251100", "202612252100", "o 한파주의보 : 대전")
                .put("t1", "한파주의보 발표").put("t2", "대전").put("t3", "2026년 12월 25일 21시 00분");
        JSONObject update = row("202612261600", "202612261700", "o 한파주의보 : 대전\no 대설경보 : 대전");
        JSONObject release = row("202612270010", "202612270900", "없음");
        WarningReport result = report("대전광역시 유성구", release, start, update);
        assertThat(result.status()).isEqualTo("ACTIVE");
        assertThat(result.referenceAt()).isEqualTo("2026-12-26T17:00+09:00");
        assertThat(result.alerts()).hasSize(2);
        assertThat(result.alerts().get(0).announcedAt()).isEqualTo("2026-12-25T11:00+09:00");
        assertThat(result.alerts().get(0).effectiveAt()).isEqualTo("2026-12-25T21:00+09:00");
        assertThat(result.alerts().get(1).effectiveAt()).isNull();
        assertThat(result.titlesAt(NOW, NOW.plusHours(1))).contains("한파주의보", "대설경보");
        assertThat(result.titlesAt(NOW.withHour(9), NOW.withHour(10))).isEqualTo("-");
    }

    @Test
    void futureBulletinsDoNotBecomeCurrentAndFailureIsNotAnAllClear() {
        JSONObject none = row("202612261600", "202612261700", "없음");
        JSONObject next = row("202612270005", "202612271800", "o 대설주의보 : 대전");
        WarningReport result = report("대전 유성구", next, none);
        assertThat(result.status()).isEqualTo("SCHEDULED");
        assertThat(result.titlesAt(NOW, NOW.plusHours(1))).isEqualTo("-");
        assertThat(result.titlesAt(NOW.withHour(17), NOW.withHour(18))).contains("대설주의보");
        assertThat(report("대전", none).status()).isEqualTo("NONE");
        assertThat(report("대전", new JSONObject()).status()).isEqualTo("UNAVAILABLE");
        assertThat(report("대전", row("202612261600", "202612261700", "")).status()).isEqualTo("UNAVAILABLE");
    }

    @Test
    void incompleteBulletinsNeverClearAnotherRegionAndWrappedAreasRetainTheirScope() {
        for (String broken : List.of("o 강풍주의보 : 부산\no 한파주의보 대전", "o 강풍주의보 : 부산\n대전",
                "o 강풍주의보 : 부산\no 한파주의보 : 대전(유성구", "o 강풍주의보 : 부산,",
                "o 강풍주의보 : 부산\no 한파주의보 : ???")) {
            assertThat(report("대전 유성구", row("202612261600", "202612261700", broken)).status())
                    .as(broken).isEqualTo("UNAVAILABLE");
        }
        assertThat(report("대전 유성구", row("202612261600", "202612261700",
                "o 한파주의보 : 부산,\n대전, 경기도(수원,\n성남)")).status()).isEqualTo("ACTIVE");
        assertThat(report("경북 울릉군", row("202612261600", "202612261700",
                "o 대설주의보 : 울릉도.독도")).status()).isNotEqualTo("NONE");
        assertThat(report("서울 서초구", row("202612261600", "202612261700",
                "o 한파주의보 : 서울(서울동남권 제외)")).status()).isEqualTo("NONE");
    }

    @Test
    void anEarlierReleasedAlertCannotSupplyTheStartOfANewOne() {
        JSONObject previous = row("202612251000", "202612251300", "o 한파주의보 : 대전")
                .put("t1", "한파주의보 발표").put("t2", "대전").put("t3", "202612251300");
        JSONObject release = row("202612261600", "202612261700", "o 없음");
        JSONObject reissued = row("202612270005", "202612270015", "o 한파주의보 : 대전");
        var result = report("대전 유성구", previous, reissued, release);
        assertThat(result.alerts()).hasSize(1);
        assertThat(result.alerts().get(0).effectiveAt()).isNull();
        assertThat(result.alerts().get(0).announcedAt()).isNull();
        assertThat(result.alerts().get(0).appliesFrom()).isEqualTo("2026-12-27T00:15+09:00");
    }

    @Test
    void nextNationwideBulletinIsNotAnAutomaticEndOfARegionalWarning() {
        var current = row("202612261600", "202612261700", "o 한파주의보 : 대전");
        var next = row("202612270005", "202612270900", "o 한파주의보 : 대전\no 강풍주의보 : 부산");
        var after = row("202612270010", "202612271000", "o 강풍주의보 : 부산");
        var result = report("대전 유성구", current, next, after);
        assertThat(result.alerts()).hasSize(1);
        assertThat(result.alerts().get(0).endsAt()).isEqualTo("2026-12-27T10:00+09:00");
    }

    @Test
    void correlatesNumberedChangesToTheirOwnEffectiveTime() {
        JSONObject mixed = row("202612261200", "202612262100", "o 한파주의보 : 대전\no 강풍주의보 : 부산")
                .put("t2", "(1) 한파주의보 발표 : 대전\n(2) 강풍주의보 발표 : 부산")
                .put("t3", "(1) 2026년 12월 26일 18시 00분\n(2) 2026년 12월 26일 21시 00분");
        var result = report("대전 유성구", mixed);
        assertThat(result.alerts().get(0).effectiveAt()).isEqualTo("2026-12-26T18:00+09:00");

        var clear = row("202612261100", "202612261100", "없음");
        var first = LocalDateTime.parse("2026-12-26T18:00");
        var second = first.plusHours(3);
        assertThat(reportAt(first.minusMinutes(1), "대전 유성구", clear, mixed).status()).isEqualTo("SCHEDULED");
        for (var at : List.of(first, first.plusHours(1))) {
            var regional = reportAt(at, "대전 유성구", mixed, clear);
            assertThat(regional.status()).as("대전 " + at).isEqualTo("ACTIVE");
            assertThat(regional.titlesAt(at, at.plusMinutes(30))).isEqualTo("한파주의보");
        }
        assertThat(reportAt(first.plusHours(1), "부산", mixed, clear).status()).isEqualTo("SCHEDULED");
        assertThat(reportAt(second, "부산", mixed, clear).status()).isEqualTo("ACTIVE");
    }

    @Test
    void ignoresContradictoryBackdatedStartAfterAnExplicitAllClear() {
        var lifted = row("202612261700", "202612261900", "없음");
        var newWarning = row("202612261915", "202612262100", "o 한파주의보 : 대전")
                .put("t2", "한파주의보 발표 : 대전").put("t3", "202612261800");
        var gap = LocalDateTime.parse("2026-12-26T20:00");
        var report = reportAt(gap, "대전 유성구", lifted, newWarning);
        assertThat(report.status()).isEqualTo("SCHEDULED");
        assertThat(report.titlesAt(gap, gap.plusHours(1))).isEqualTo("-");
        assertThat(report.titlesAt(gap.plusHours(1), gap.plusHours(2))).contains("한파주의보");
        assertThat(report.alerts().get(0).effectiveAt()).isNull();
    }

    @Test
    void overlappingNationalReportsPreserveTheOriginalDistrictChangesInEitherOrder() {
        var cold = row("202612251100", "202612252100", "o 한파주의보 : 경기도(과천, 시흥), 서울")
                .put("tmSeq", 229).put("t1", "강풍주의보·한파주의보 발표")
                .put("t2", "(1) 강풍주의보 발표 : 충청남도(당진)\\n(7) 한파주의보 발표 : 경기도(과천, 시흥), 서울")
                .put("t3", "(1) 강풍주의보 발표 : 2026년 12월 25일 11시 00분\\n(7) 한파주의보 발표 : 2026년 12월 25일 21시 00분");
        var snow = row("202612252100", "202612252100", "o 한파주의보 : 경기도(과천, 시흥), 서울\no 대설주의보 : 제주도")
                .put("tmSeq", 250).put("t2", "(1) 대설주의보 발표 : 제주도").put("t3", "(1) 2026년 12월 25일 21시 00분");
        var latest = row("202612261100", "202612261100", "o 한파주의보 : 경기도(과천), 서울(서울동남권 제외)");
        for (var value : List.of(report("서울 종로구", latest, cold, snow), report("경기 과천시", snow, cold, latest))) {
            assertThat(value.status()).isEqualTo("ACTIVE");
            assertThat(value.bulletinAt()).isEqualTo("2026-12-26T11:00+09:00");
            assertThat(value.alerts()).singleElement().satisfies(alert -> {
                assertThat(alert.announcedAt()).isEqualTo("2026-12-25T11:00+09:00");
                assertThat(alert.effectiveAt()).isEqualTo("2026-12-25T21:00+09:00");
            });
        }
        assertThat(report("서울 송파구", latest, cold, snow).status()).isEqualTo("NONE");
        assertThat(report("제주 제주시", cold, snow).alerts().get(0).announcedAt()).isEqualTo("2026-12-25T21:00+09:00");
    }

    @Test
    void aReplacementIsMatchedToItsOwnChangeEvenWhenAnotherSectionNamesTheSameDistrict() {
        var replaced = row("202612261100", "202612261700", "o 한파주의보 : 경기(군포), 서울")
                .put("t1", "강풍주의보 발표·한파주의보 변경")
                .put("t2", "(1) 강풍주의보 발표 : 인천, 서울\n(2) 한파주의보 변경 : 경기(군포), 서울")
                .put("t3", "(1) 2026년 12월 26일 12시 00분\n(2) 2026년 12월 26일 17시 00분");
        for (String area : List.of("서울 종로구", "경기 군포시")) {
            assertThat(report(area, replaced).alerts().get(0).effectiveAt()).isEqualTo("2026-12-26T17:00+09:00");
        }
    }

    @Test
    void supersededChangesDoNotCrossAWithdrawalAtTheSameReference() {
        var cold = row("202612251100", "202612252100", "o 한파주의보 : 서울")
                .put("t1", "한파주의보 발표").put("t2", "서울").put("t3", "202612252100");
        var cancellation = row("202612251700", "202612252100", "없음")
                .put("t2", "한파주의보 취소 : 서울");
        var reissued = row("202612252000", "202612252100", "o 한파주의보 : 서울");
        assertThat(report("서울 종로구", cancellation, cold).status()).isEqualTo("NONE");
        assertThat(report("서울 종로구", cancellation, cold, reissued).alerts().get(0).announcedAt()).isNull();
    }

    @Test
    void aMorningNoticeDoesNotBreakTheContinuityOfAnEveningWarningIssuedLater() {
        var early = row("202612251100", "202612252100", "o 한파주의보 : 서울");
        var local = row("202612252030", "202612252030", "o 대설주의보 : 전남광주통합시(함평)")
                .put("t2", "(1) 대설주의보 발표 : 전남광주통합시(함평)").put("t3", "(1) 202612252030");
        var other = row("202612252100", "202612252100", "o 대설주의보 : 전남광주통합시(함평, 담양)\no 한파주의보 : 서울")
                .put("t2", "(1) 대설주의보 발표 : 전남광주통합시(담양)").put("t3", "(1) 202612252100");
        var hour = LocalDateTime.parse("2026-12-25T21:00");
        for (var at : List.of(hour.minusMinutes(1), hour, hour.plusMinutes(1))) {
            var found = at.isBefore(hour) ? reportAt(at, "전남 함평군", early, local)
                    : reportAt(at, "전남 함평군", early, local, other);
            assertThat(found.status()).as(at.toString()).isEqualTo("ACTIVE");
            assertThat(found.alerts().get(0).effectiveAt()).as(at.toString()).isEqualTo("2026-12-25T20:30+09:00");
        }
    }

    @Test
    void aNewGradeSupersedesTheEarlierNoticeOnlyForTheAffectedDistrict() {
        for (String before : List.of("강풍경보", "강풍주의보")) {
            String after = before.equals("강풍경보") ? "강풍주의보" : "강풍경보";
            var early = row("202612251100", "202612252100", "o " + before + " : 대전, 서울\no 한파주의보 : 인천")
                    .put("t2", "(1) " + before + " 발표 : 대전, 서울\n(2) 한파주의보 발표 : 인천")
                    .put("t3", "(1) 202612251100\n(2) 202612252100");
            var upgrade = row("202612251400", "202612251400", "o " + after + " : 대전\no " + before + " : 서울")
                    .put("t2", "(1) " + after + " 변경 : 대전").put("t3", "(1) 202612251400");
            for (var at : List.of("2026-12-25T20:59","2026-12-25T21:00")) {
                var now = LocalDateTime.parse(at);
                var report = reportAt(now, "대전 중구", early, upgrade);
                assertThat(report.alerts()).as(before + " " + at).extracting(WarningReport.Alert::title).containsExactly(after);
                assertThat(reportAt(now, "서울 중구", upgrade, early).alerts()).extracting(WarningReport.Alert::title)
                        .containsExactly(before);
            }
        }
    }

    private static JSONObject row(String issued, String reference, String text) {
        return new JSONObject().put("tmFc", issued).put("t5", reference).put("t6", text);
    }

    private static WarningReport report(String location, JSONObject... rows) {
        return reportAt(NOW, location, rows);
    }

    private static WarningReport reportAt(LocalDateTime at, String location, JSONObject... rows) {
        JSONObject response = new JSONObject().put("header", new JSONObject().put("resultCode", "00"))
                .put("body", new JSONObject().put("items", new JSONObject().put("item", new JSONArray(rows))));
        return WarningBulletins.parse(new JSONObject().put("response", response).toString(),
                WeatherArea.from(location), at, "2026-12-26T15:30:00Z");
    }

    @Test
    void terrainZonesRespectTheAddressAndDoNotAssumeOneTimeForSeparateNotices() {
        var warning = row("202612261100", "202612262100",
                "o 한파주의보 : 강원도(평창산지, 홍천산지, 양구평지, 양구산지, 인제평지, 인제산지)\n"
                + "o 건조주의보 : 강원도(동해평지, 동해산지, 강릉평지), 경상북도(울진평지)")
                .put("t1", "건조주의보 발표").put("t2", "강원도(동해산지)").put("t3", "202612262100");
        for (String location : List.of("강원특별자치도 평창군 대관령면", "강원 홍천군 내면", "강원 양구군",
                "강원 인제군", "강원 강릉시 교동", "경북 울진군 울진읍", "강원 동해시")) {
            assertThat(report(location, warning).status()).as(location).isEqualTo("ACTIVE");
        }
        assertThat(report("강원 동해시", warning).alerts().get(0).effectiveAt()).isNull();
        for (String location : List.of("강원 평창군 평창읍", "강원 홍천군 남면", "강원 강릉시 연곡면",
                "경북 울진군 금강송면", "대관령면 · 강원 평창군 평창읍")) {
            assertThat(report(location, warning).status()).as(location).isEqualTo("NONE");
        }
        for (String location : List.of("강원 평창군", "강원 홍천군 중앙로 1", "강원 강릉시", "경북 울진군")) {
            assertThat(report(location, warning).status()).as(location).isEqualTo("CHECK_AREA");
        }
        assertThat(WeatherArea.from("강원 평창군 진부면").matches("강원도(평창군산지)")).isEqualTo(WeatherArea.Match.YES);
    }
}
