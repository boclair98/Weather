package com.example.WebSideProject.dto;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record WeatherPlannerDto(
        String locationName,
        String recommendedDayLabel,
        String recommendedPeriodLabel,
        String headline,
        List<DayPlan> days,
        List<String> packingChecklist,
        ForecastProvenanceDto provenance
) {

    public static WeatherPlannerDto from(String locationName, List<DailyWeatherDto> forecasts) {
        if (forecasts == null || forecasts.isEmpty()) {
            throw new IllegalArgumentException("3일 플래너를 만들 예보가 없습니다.");
        }

        List<DayPlan> plans = forecasts.stream().map(DayPlan::from).toList();
        DayPlan recommended = plans.stream()
                .filter(plan -> plan.bestPeriodScore() >= 0 && !"UNAVAILABLE".equals(plan.bestPeriod()))
                .max(Comparator.comparingInt(DayPlan::bestPeriodScore))
                .orElse(null);
        boolean complete = forecasts.stream().allMatch(daily -> List.of(
                daily.morning(), daily.afternoon(), daily.evening()
        ).stream().allMatch(WeatherDto::hasCoreWeatherData));
        boolean assessed = plans.stream().anyMatch(day -> day.averageScore() >= 0);
        String unavailable = assessed ? "추천 보류" : "자료 부족";
        String headline = recommended == null
                ? assessed ? "추천할 만한 대표 시간이 없어요." : "예보 자료가 부족해 3일 일정을 비교할 수 없어요."
                : complete
                    ? recommended.dayLabel() + " " + recommended.bestPeriodLabel() + " · 대표 예보 중 외출 부담이 가장 적어요."
                    : "확인된 예보에서는 " + recommended.dayLabel() + " " + recommended.bestPeriodLabel() + " 예보를 참고해 주세요.";

        return new WeatherPlannerDto(
                locationName == null || locationName.isBlank() ? "선택 위치" : locationName,
                recommended == null ? unavailable : recommended.dayLabel(),
                recommended == null ? unavailable : recommended.bestPeriodLabel(),
                headline,
                plans,
                buildPackingChecklist(forecasts),
                ForecastProvenanceDto.from(forecasts)
        );
    }

    private static List<String> buildPackingChecklist(List<DailyWeatherDto> forecasts) {
        Set<String> items = new LinkedHashSet<>();
        for (DailyWeatherDto daily : forecasts) {
            for (WeatherDto weather : daily.remainingWeather()) {
                if (weather.isOfficialWarningRisk()) items.add("기상특보 확인");
                if (weather.isRainRisk()) items.add(weather.isWindRisk() ? "방수 겉옷" : "접이식 우산");
                if ("2".equals(weather.getPty()) || "3".equals(weather.getPty())) items.add("미끄럼 방지 신발");
                if (weather.isAirQualityRisk()) items.add("KF 마스크");
                if (weather.isUvRisk()) items.add("선크림·모자");
                if (weather.getWeatherWarningTitle() != null && weather.getWeatherWarningTitle().contains("한파")) {
                    items.add("방한 겉옷·장갑");
                } else if (weather.isTemperatureRisk()) {
                    items.add(Integer.parseInt(weather.getTmp()) <= 5 ? "방한 겉옷·장갑" : "물·체온 조절 용품");
                }
                if (weather.isWindRisk()) items.add("바람에 안전한 소지품");
            }
        }
        if (items.isEmpty()) {
            boolean anyCompletePeriod = forecasts.stream()
                    .flatMap(daily -> List.of(daily.morning(), daily.afternoon(), daily.evening()).stream())
                    .anyMatch(WeatherDto::hasCoreWeatherData);
            items.add(anyCompletePeriod ? "기본 외출 준비" : "외출 전 최신 예보 확인");
        }
        return new ArrayList<>(items);
    }

    public record DayPlan(
            String dayLabel,
            String forecastDate,
            int averageScore,
            String scoreLabel,
            String riskLevel,
            String bestPeriod,
            String bestPeriodLabel,
            int bestPeriodScore,
            String temperatureRange,
            String rainSummary,
            String keyAction
    ) {
        private static DayPlan from(DailyWeatherDto daily) {
            List<WeatherDto> periods = List.of(daily.morning(), daily.afternoon(), daily.evening());
            int average = (int) Math.round(periods.stream()
                    .mapToInt(WeatherDto::getOutingScore)
                    .filter(score -> score >= 0)
                    .average()
                    .orElse(-1));
            List<Integer> temperatures = periods.stream().map(DayPlan::temperature)
                    .filter(value -> value != null).toList();
            String temperatureRange = temperatures.isEmpty() ? "기온 자료 없음"
                    : temperatures.stream().mapToInt(Integer::intValue).min().orElseThrow() + "°C ~ "
                        + temperatures.stream().mapToInt(Integer::intValue).max().orElseThrow() + "°C";
            boolean hasRecommendation = average >= 0 && daily.bestOutingScore() >= 0
                    && !"UNAVAILABLE".equals(daily.bestPeriod());

            List<WeatherDto> remaining = daily.remainingWeather();
            boolean uncertain = remaining.isEmpty() || remaining.stream().allMatch(point ->
                    point.isFallbackData() || point.warningUnknown() || !point.hasCoreWeatherData());
            boolean warning = remaining.stream().anyMatch(WeatherDto::isOfficialWarningRisk);
            boolean caution = remaining.stream().anyMatch(point -> !point.canRecommend() && point.hasCoreWeatherData());
            String label = average < 0 ? "자료 없음" : !hasRecommendation ? "추천 보류"
                    : caution || warning ? "시간별 주의" : scoreLabel(average);
            String risk = warning ? "HIGH" : average < 0 || uncertain ? "UNKNOWN"
                    : !hasRecommendation ? "HIGH" : caution && average >= 80 ? "MEDIUM" : riskLevel(average);
            return new DayPlan(
                    daily.dayLabel(),
                    daily.forecastDate(),
                    average,
                    label,
                    risk,
                    hasRecommendation ? daily.bestPeriod() : "UNAVAILABLE",
                    daily.bestPeriodLabel(),
                    hasRecommendation ? daily.bestOutingScore() : -1,
                    temperatureRange,
                    daily.rainSummary(),
                    keyAction(remaining, daily)
            );
        }

        private static Integer temperature(WeatherDto weather) {
            String value = weather.getTmp();
            if (value == null || value.isBlank()) return null;
            try {
                int parsed = Integer.parseInt(value);
                return parsed >= -100 && parsed <= 100 ? parsed : null;
            } catch (NumberFormatException ignored) {
                return null;
            }
        }

        private static String scoreLabel(int score) {
            if (score < 0) return "자료 없음";
            if (score >= 85) return "아주 좋음";
            if (score >= 70) return "무난";
            if (score >= 50) return "준비 필요";
            return "일정 조정 권장";
        }

        private static String riskLevel(int score) {
            if (score < 0) return "UNKNOWN";
            if (score >= 80) return "LOW";
            if (score >= 60) return "MEDIUM";
            return "HIGH";
        }

        private static String keyAction(List<WeatherDto> periods, DailyWeatherDto daily) {
            if (periods.stream().anyMatch(WeatherDto::isOfficialWarningRisk)) {
                return "출발 전 공식 기상특보를 확인하세요.";
            }
            if (periods.stream().noneMatch(WeatherDto::hasCoreWeatherData)
                    && periods.stream().noneMatch(WeatherDto::hasTemperatureData)) {
                return "예보 자료가 부족해요. 외출 전 최신 예보를 확인하세요.";
            }
            if (periods.stream().anyMatch(point -> List.of("2", "3").contains(
                    point.getPty() == null ? "" : point.getPty()))) {
                return "눈·빙판에 대비해 미끄럽지 않은 신발을 준비하세요.";
            }
            if (periods.stream().anyMatch(point -> point.isRainRisk() && point.isWindRisk())) {
                return "비바람에 대비해 방수 겉옷을 준비하세요.";
            }
            if (periods.stream().anyMatch(WeatherDto::isRainRisk)) {
                if (daily.bestOutingScore() < 0 || "UNAVAILABLE".equals(daily.bestPeriod())) {
                    return "우산을 챙기고 출발 전 비 예보를 다시 확인하세요.";
                }
                return "우산을 챙기고 " + daily.bestPeriodLabel() + " 이동을 우선하세요.";
            }
            if (periods.stream().anyMatch(WeatherDto::isAirQualityRisk)) {
                return "마스크를 챙기고 야외 체류를 짧게 조절하세요.";
            }
            if (periods.stream().anyMatch(WeatherDto::isUvRisk)) {
                return "한낮 자외선 차단을 준비하세요.";
            }
            List<Integer> temperatures = periods.stream().map(DayPlan::temperature)
                    .filter(value -> value != null).toList();
            double maximumTemperature = temperatures.stream().mapToInt(Integer::intValue).max().orElse(Integer.MIN_VALUE);
            double minimumTemperature = temperatures.stream().mapToInt(Integer::intValue).min().orElse(Integer.MAX_VALUE);
            if (maximumTemperature >= 28) {
                return "한낮 더위를 피하고 마실 물을 챙기세요.";
            }
            if (minimumTemperature <= 5) {
                return "보온 겉옷을 챙기고 체감 추위에 대비하세요.";
            }
            if (periods.stream().anyMatch(WeatherDto::isTemperatureRisk)) {
                return "시간대별 기온 차에 맞춰 겹쳐 입으세요.";
            }
            if (daily.bestOutingScore() < 0 || "UNAVAILABLE".equals(daily.bestPeriod())) {
                return "외출 전 예보와 기상특보를 다시 확인하세요.";
            }
            return daily.bestPeriodLabel() + " 예보를 확인해 보세요.";
        }
    }
}
