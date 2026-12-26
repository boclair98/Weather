package com.example.WebSideProject.dto;

import java.util.Map;

public final class WeatherCondition {
    private static final Map<String, String> SKIES = Map.of("1", "맑음", "3", "구름많음", "4", "흐림");
    private static final Map<String, String> PRECIPITATION = Map.of(
            "0", "없음", "1", "비", "2", "비·눈", "3", "눈", "4", "소나기");
    private WeatherCondition() {}

    public static String sky(String code) {
        return SKIES.getOrDefault(code == null ? "" : code, "자료 없음");
    }

    public static String precipitation(String code) {
        return PRECIPITATION.getOrDefault(code == null ? "" : code, "자료 없음");
    }

    static String skyCode(String label) {
        return codeFor(SKIES, label);
    }

    static String precipitationCode(String label) {
        return codeFor(PRECIPITATION, label);
    }

    private static String codeFor(Map<String, String> names, String label) {
        if (label == null) return null;
        String value = label.replace(" ", "");
        for (var item : names.entrySet()) {
            if (item.getValue().equals(value)) return item.getKey();
        }
        return null;
    }

    public static String describe(String sky, String precipitation) {
        boolean skyKnown = sky != null && !sky.isBlank() && !"자료 없음".equals(sky);
        if (precipitation == null || precipitation.isBlank() || "자료 없음".equals(precipitation)) {
            return skyKnown ? sky + " · 강수형태 미확인" : "자료 없음";
        }
        if ("없음".equals(precipitation)) return skyKnown ? sky : "강수 없음 · 하늘 미확인";
        return skyKnown ? sky + " · " + precipitation : precipitation + " · 하늘 미확인";
    }
}
