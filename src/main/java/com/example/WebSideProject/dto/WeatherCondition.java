package com.example.WebSideProject.dto;

public final class WeatherCondition {
    private WeatherCondition() {}

    public static String sky(String code) {
        return switch (code == null ? "" : code) {
            case "1" -> "맑음";
            case "3" -> "구름많음";
            case "4" -> "흐림";
            default -> "자료 없음";
        };
    }

    public static String precipitation(String code) {
        return switch (code == null ? "" : code) {
            case "0" -> "없음";
            case "1" -> "비";
            case "2" -> "비·눈";
            case "3" -> "눈";
            case "4" -> "소나기";
            default -> "자료 없음";
        };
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
