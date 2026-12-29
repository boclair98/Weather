package com.example.WebSideProject.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.example.WebSideProject.service.WeatherArea.Match;
import static com.example.WebSideProject.service.WeatherArea.Match.*;

/**
 * Districts and subdistricts in the KMA land warning table (checked 2026-12-30).
 * https://www.weather.go.kr/w/forecast/guide/wrn-area.do
 * A suffix (e.g. 남부) is meaningful only under its province and parent city.
 * Absence of the required 읍/면/동 must not silently turn a warning into NONE.
 */
final class WarningZones {
    private WarningZones() {}

    private record Division(String province, String district, Map<String, String> members) {
        Match compare(WeatherArea location, String zone) {
            if (location.district().isBlank()) return UNCERTAIN;
            if (!district.isEmpty() && !district.equals(location.district())) return NO;
            if (includes(location, members.get(zone))) return YES;
            return members.values().stream().anyMatch(names -> includes(location, names)) ? NO : UNCERTAIN;
        }

        private boolean includes(WeatherArea location, String names) {
            for (String name : names.split(" ")) {
                if (name.equals("*동") && location.hasDong()) return true;
                if (location.hasUnit(name)) return true;
            }
            return false;
        }
    }

    private static final List<Division> DIVISIONS = List.of(
            new Division("서울", "", Map.of(
                    "서울동남권", "강동구 송파구 강남구 서초구",
                    "서울동북권", "도봉구 노원구 강북구 성북구 동대문구 중랑구 성동구 광진구",
                    "서울서남권", "강서구 양천구 구로구 영등포구 동작구 관악구 금천구",
                    "서울서북권", "은평구 종로구 마포구 서대문구 중구 용산구")),
            new Division("부산", "", Map.of(
                    "부산동부", "기장군 해운대구 수영구 남구",
                    "부산중부", "금정구 북구 동래구 연제구 부산진구 사상구",
                    "부산서부", "강서구 사하구 서구 중구 동구 영도구")),
            new Division("울산", "", Map.of("울산동부", "북구 동구 중구 남구", "울산서부", "울주군")),
            new Division("광주", "", Map.of("광주동부", "동구 서구 남구 북구", "광주서부", "광산구")),
            new Division("세종", "", Map.of(
                    "세종북부", "소정면 전의면 전동면 조치원읍",
                    "세종남부", "연서면 연기면 연동면 부강면 금남면 장군면 *동")),
            new Division("대구", "", Map.of(
                    "대구중부", "중구 동구 서구 남구 북구 수성구 달서구",
                    "달성", "달성군", "군위", "군위군")),
            new Division("대구", "달성군", Map.of(
                    "달성북부", "다사읍 하빈면", "달성남부", "화원읍 논공읍 옥포읍 가창면 유가읍 현풍읍 구지면")),
            new Division("인천", "", Map.of(
                    "인천북부", "서구 서해구 검단구 부평구 계양구",
                    "인천남부", "동구 제물포구 미추홀구 연수구 남동구",
                    "인천영종", "영종구 영종동 영종1동 영종2동 운서동 용유동",
                    "강화", "강화군", "옹진", "옹진군")),
            new Division("경기", "파주시", Map.of(
                    "파주동북부", "문산읍 법원읍 파주읍 적성면 파평면",
                    "파주서북부", "장단면 군내면 진서면 진동면",
                    "파주남부", "조리읍 광탄면 탄현면 월롱면 *동")),
            new Division("경기", "용인시", Map.of(
                    "용인서북부", "기흥구 수지구",
                    "용인동북부", "포곡읍 모현읍 양지면",
                    "용인남부", "이동읍 남사읍 원삼면 백암면")),
            new Division("경기", "여주시", Map.of(
                    "여주서부", "산북면 금사면 흥천면 대신면 세종대왕면",
                    "여주동남부", "가남읍 점동면 북내면 강천면 여흥동 중앙동 오학동")),
            new Division("경기", "양평군", Map.of(
                    "양평동부", "단월면 청운면 양동면 지평면 용문면",
                    "양평서부", "양평읍 강상면 강하면 옥천면 양서면 서종면 개군면")),
            new Division("충남", "홍성군", Map.of(
                    "홍성동부", "홍성읍 광천읍 홍북읍 금마면 홍동면 장곡면", "홍성서부", "은하면 결성면 서부면 갈산면 구항면"))
    );

    // KMA lists the mountain 읍/면/동 individually. The rest of the same
    // district is the lowland. Do not infer a side from a POI or road name.
    private static final Map<String, String> MOUNTAINS = Map.ofEntries(
            Map.entry("강원 동해시", "삼화동 신흥동 비천동 이로동 달방동 이기동"),
            Map.entry("강원 삼척시", "도계읍 미로면 하장면 노곡면 가곡면 신기면"),
            Map.entry("강원 속초시", "대포동 노학동 도문동 설악동"),
            Map.entry("강원 고성군", "간성읍 수동면"),
            Map.entry("강원 양양군", "강현면 서면 현북면"),
            Map.entry("강원 평창군", "진부면 대관령면"),
            Map.entry("강원 강릉시", "연곡면 성산면 왕산면"),
            Map.entry("강원 정선군", "여량면 임계면 북평면 화암면 사북읍 고한읍"),
            Map.entry("강원 홍천군", "내면"),
            Map.entry("강원 양구군", "해안면"),
            Map.entry("강원 인제군", "서화면 북면 기린면 상남면"),
            Map.entry("경북 영양군", "수비면 일월면"),
            Map.entry("경북 봉화군", "석포면 소천면 재산면"),
            Map.entry("경북 울진군", "금강송면"));

    static Optional<Match> terrain(WeatherArea location, List<String> parts) {
        String mountains = MOUNTAINS.get(location.label());
        if (mountains == null) return Optional.empty();
        String district = location.district();
        String shortName = district.substring(0, district.length() - 1);
        boolean high = parts.contains(shortName + "산지") || parts.contains(district + "산지");
        boolean low = parts.contains(shortName + "평지") || parts.contains(district + "평지");
        if (!high && !low) return Optional.empty();
        if (high && low) return Optional.of(YES);
        String town = location.units().size() > 1 ? location.units().get(1) : "";
        if (!town.matches("[가-힣0-9]+[읍면동]")) return Optional.of(UNCERTAIN);
        boolean mountain = List.of(mountains.split(" ")).contains(town);
        return Optional.of(mountain == high ? YES : NO);
    }

    static Optional<Match> match(WeatherArea location, String part) {
        String province = location.province();
        String code = part.replace("파주북동부", "파주동북부");
        for (Division division : DIVISIONS) {
            if (!division.province.equals(province)) continue;
            String key = division.members.containsKey(code) ? code : province + code;
            if (!division.members.containsKey(key)) continue;
            if ("용인시".equals(location.district()) && location.hasUnit("처인구") && location.hasDong()) {
                return Optional.of(key.equals("용인동북부") ? YES : NO);
            }
            return Optional.of(division.compare(location, key));
        }
        return Optional.empty();
    }

    static Match westIslands(WeatherArea location, String text) {
        if (!location.province().equals("인천")) return NO;
        if (location.district().isBlank()) return UNCERTAIN;
        boolean all = text.equals("서해5도");
        boolean north = text.contains("백령") || text.contains("대청") || text.contains("소청");
        boolean south = text.contains("연평") || text.contains("우도");
        if (location.district().startsWith("강화")) {
            if (!all && north && !south) return NO;
            if (location.hasUnit("우도")) return all || south ? YES : UNCERTAIN;
            return location.hasUnit("서도면") || !location.hasTown() ? UNCERTAIN : NO;
        }
        if (!location.district().startsWith("옹진")) return NO;
        if (location.hasUnit("백령면") || location.hasUnit("대청면")) return all || north ? YES : south ? NO : UNCERTAIN;
        if (location.hasUnit("연평면")) return all || south ? YES : north ? NO : UNCERTAIN;
        return location.hasTown() ? NO : UNCERTAIN;
    }
}
