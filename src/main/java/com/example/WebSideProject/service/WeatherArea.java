package com.example.WebSideProject.service;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Use the address after the place name. A POI name is not an administrative boundary. */
record WeatherArea(String province, String district, List<String> units) {
    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("서울", "서울"), Map.entry("경기", "경기"), Map.entry("인천", "인천"),
            Map.entry("부산", "부산"), Map.entry("울산", "울산"), Map.entry("대구", "대구"),
            Map.entry("대전", "대전"), Map.entry("세종", "세종"), Map.entry("광주", "광주"),
            Map.entry("제주", "제주"), Map.entry("강원", "강원"), Map.entry("경상북", "경북"),
            Map.entry("경상남", "경남"), Map.entry("충청남", "충남"), Map.entry("충청북", "충북"),
            Map.entry("전라남", "전남"), Map.entry("전라북", "전북"), Map.entry("전북", "전북"),
            Map.entry("전남", "전남"), Map.entry("충남", "충남"), Map.entry("충북", "충북"),
            Map.entry("경북", "경북"), Map.entry("경남", "경남"), Map.entry("전남광주통합", "전남광주"),
            Map.entry("전남광주", "전남광주"));
    private static final Pattern SUFFIX = Pattern.compile("(?:특별자치도|특별자치시|자치도|특별시|광역시|도|시)$");

    static List<String> addressParts(String location) {
        String text = location == null ? "" : location;
        return List.of(text.substring(text.lastIndexOf('·') + 1).strip().split("\\s+"));
    }

    static WeatherArea from(String location) {
        List<String> fields = addressParts(location);
        String province = provinceOf(fields.get(0));
        String district = fields.size() > 1 ? fields.get(1) : "";
        if (province.isEmpty()) {
            String city = fields.get(0).replaceFirst("시$", "");
            province = switch (city) {
                case "서울시청", "강남역", "홍대입구역", "서울역" -> "서울";
                case "수원", "성남" -> "경기";
                case "춘천" -> "강원";
                case "청주" -> "충북";
                case "창원" -> "경남";
                case "전주" -> "전북";
                default -> "";
            };
            district = fields.get(0).endsWith("시") ? fields.get(0) : "";
        }
        List<String> units = fields.subList(1, fields.size());
        if ("전남광주".equals(province) && !district.isBlank()) {
            if (List.of("광산구", "동구", "서구", "남구", "북구").contains(district)) province = "광주";
            else if (district.endsWith("시") || district.endsWith("군")) province = "전남";
        }
        return new WeatherArea(province, district, units);
    }

    private static String provinceOf(String word) {
        return ALIASES.getOrDefault(SUFFIX.matcher(word).replaceFirst(""), "");
    }

    boolean hasUnit(String name) {
        return units.contains(name);
    }

    boolean hasTown() {
        return units.stream().anyMatch(unit -> unit.endsWith("면") || unit.endsWith("읍") || unit.endsWith("동"));
    }

    boolean hasDong() {
        return units.stream().anyMatch(unit -> unit.endsWith("동"));
    }

    enum Match {
        YES, UNCERTAIN, NO;

        Match invert() {
            return this == YES ? NO : this == NO ? YES : UNCERTAIN;
        }
    }

    Match matches(String area) {
        String text = area.strip().replaceAll("\\s+", "");
        if ("전국".equals(text)) return Match.YES;
        if (text.contains("바다") || text.contains("해상")) return Match.NO;
        if (text.startsWith("서해5도") || text.equals("백령도.대청도") || text.equals("연평도.우도")) {
            return WarningZones.westIslands(this, text);
        }
        if (text.startsWith("울릉도") || text.equals("독도")) {
            if (!province.equals("경북")) return Match.NO;
            if (district.isBlank()) return Match.UNCERTAIN;
            return district.startsWith("울릉") ? Match.YES : Match.NO;
        }
        if (text.startsWith("흑산도") || text.startsWith("거문도")) {
            return province.equals("전남") ? subArea(text) : Match.NO;
        }
        String name = text.split("\\(", 2)[0];
        String parent = provinceOf(name);
        if (parent.isEmpty()) {
            if (!province.isEmpty() && text.startsWith(province)) return subArea(text.substring(province.length()));
            return Match.NO;
        }
        boolean combined = "전남광주".equals(parent) && List.of("전남","광주").contains(province);
        if (!province.equals(parent) && !combined) return Match.NO;
        if (name.equals(text)) {
            if ("인천".equals(province)) return WarningZones.westIslands(this, "서해5도").invert();
            return Match.YES;
        }
        if (!text.endsWith(")")) return Match.UNCERTAIN;
        String body = text.substring(name.length() + 1, text.length() - 1);
        Match match = subArea(body);
        // KMA's Incheon land zone excludes the West Sea islands even for
        // "옹진", "강화", or an exclusion of another part of Incheon.
        if (!province.equals("인천") || match == Match.NO) return match;
        if (body.equals("서해5도")) return WarningZones.westIslands(this, body);
        return switch (WarningZones.westIslands(this, "서해5도")) {
            case YES -> Match.NO;
            case NO -> match;
            case UNCERTAIN -> Match.UNCERTAIN;
        };
    }

    private Match subArea(String body) {
        if (district.isBlank() || body.isBlank() || body.contains("일부")) return Match.UNCERTAIN;
        // A trailing 제외 applies to the list, even when a part has a separate nested exclusion.
        boolean excludeList = body.endsWith("제외");
        Match result = Match.NO;
        List<String> parts = WarningBulletins.areas(body.replaceFirst("제외$", "").replace('·', ','));
        var terrain = WarningZones.terrain(this, parts);
        if (terrain.orElse(Match.NO) == Match.YES) return excludeList ? Match.NO : Match.YES;
        for (String part : parts) {
            Match match = matchPart(part);
            if (match == Match.YES) return excludeList ? Match.NO : Match.YES;
            if (match == Match.UNCERTAIN) result = match;
        }
        return excludeList ? result.invert() : result;
    }

    private Match matchPart(String part) {
        String city = district.replaceFirst("(?<=..)[시군구]$", "");
        if (part.equals(district) || part.equals(city)) return Match.YES;
        if ("전남".equals(province)) {
            if (part.startsWith("흑산도")) return islandDistrict("신안", "흑산면");
            if (part.startsWith("거문도")) return islandDistrict("여수", "삼산면");
        }
        if (part.startsWith("서해5도")) return WarningZones.westIslands(this, part);
        if (part.endsWith("제외)") && part.contains("(")) {
            int open = part.indexOf('(');
            String outer = part.substring(0, open);
            Match parent = matchPart(outer);
            if (parent != Match.YES) return parent;
            String omitted = part.substring(open + 1, part.length() - 3);
            if ("서해5도".equals(omitted)) return WarningZones.westIslands(this, omitted).invert();
            if (hasUnit(omitted) || hasUnit(omitted + "리")) return Match.NO;
            if (omitted.endsWith("면") && hasTown()) return Match.YES;
            return Match.UNCERTAIN;
        }
        var terrain = WarningZones.terrain(this, List.of(part));
        if (terrain.isPresent()) return terrain.get();
        var division = WarningZones.match(this, part);
        if (division.isPresent()) return division.get();
        if (part.startsWith(city)) {
            String unit = part.substring(city.length()).replaceFirst("^[군시]", "");
            if (hasUnit(unit) || hasUnit(unit + "리")) return Match.YES;
            if (unit.endsWith("면") && hasTown()) return Match.NO;
            return Match.UNCERTAIN;
        }
        if (part.startsWith(province) || part.contains("권역") || part.endsWith("권")
                || "제주".equals(province) || "세종".equals(province)
                || part.matches("(동|서|남|북|중)부")) return Match.UNCERTAIN;
        return Match.NO;
    }

    private Match islandDistrict(String county, String town) {
        if (!district.startsWith(county)) return Match.NO;
        return hasUnit(town) ? Match.YES : hasTown() ? Match.NO : Match.UNCERTAIN;
    }

    String label() {
        return (province + " " + district).trim();
    }
}
