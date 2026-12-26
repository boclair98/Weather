package com.example.WebSideProject.dto;

import com.example.WebSideProject.Enum.AgeGroup;
import com.example.WebSideProject.Enum.ActivityType;
import com.example.WebSideProject.Enum.GenderType;
import com.example.WebSideProject.Enum.TemperatureSensitivity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Clock;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

public record DailyWeatherDto(
        WeatherDto morning,
        WeatherDto afternoon,
        WeatherDto evening,
        String bestPeriod,
        String bestPeriodLabel,
        int bestOutingScore,
        String headline,
        String temperatureTrend,
        String rainSummary,
        String dayLabel,
        String forecastDate,
        @JsonIgnore int earliestHour,
        @JsonIgnore List<WeatherDto> hourlySource
) {
    public record Outlook(String time, int score, String holdReason, Integer feelsLike,
                          String outer, String footwear, String essentials) {}

    public List<Outlook> getOutlook() {
        return hourlySource.stream().map(point -> new Outlook(
                point.getTime().substring(0, 2) + ":" + point.getTime().substring(2),
                point.getOutingScore(), point.getHoldReason(), point.getPersonalizedFeelsLikeTemperature(),
                point.getOuterAdvice(), point.getFootwearAdvice(), point.getEssentials()
        )).toList();
    }

    public DailyWeatherDto withHours(List<WeatherDto> hours) {
        List<WeatherDto> remaining = hours.stream()
                .filter(point -> point.getTime() != null && point.getTime().matches("(?:[01][0-9]|2[0-3])00"))
                .filter(point -> Integer.parseInt(point.getTime().substring(0, 2)) >= earliestHour)
                .sorted(java.util.Comparator.comparing(WeatherDto::getTime))
                .toList();
        return new DailyWeatherDto(morning, afternoon, evening, bestPeriod, bestPeriodLabel, bestOutingScore,
                headline, temperatureTrend, hours.isEmpty() ? rainSummary : summarizeUpcomingRain(remaining),
                dayLabel, forecastDate, earliestHour, remaining);
    }

    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");

    // Compare representative scores at 09/12/21, but never infer a dry evening from 21:00 alone.
    List<WeatherDto> remainingWeather() {
        if (!hourlySource.isEmpty()) return hourlySource;
        List<WeatherDto> samples = new java.util.ArrayList<>();
        if (earliestHour <= 9) samples.add(morning);
        if (earliestHour <= 12) samples.add(afternoon);
        if (earliestHour <= 21) samples.add(evening);
        return List.copyOf(samples);
    }

    private static String summarizeUpcomingRain(List<WeatherDto> hours) {
        if (hours.isEmpty()) return "남은 시간별 예보 없음";
        WeatherDto first = hours.stream().filter(WeatherDto::isRainRisk).findFirst().orElse(null);
        if (first != null) {
            String condition = hasPrecipitation(first) ? first.getCondition() : "강수 가능성";
            String probability = first.getPop() != null && first.getPop().matches("[0-9]{1,3}")
                    ? " · 강수확률 " + first.getPop() + "%" : " · 강수확률 미확인";
            return first.getTime().substring(0, 2) + ":00 " + condition + probability;
        }
        if (hours.stream().anyMatch(hour -> !hour.hasPrecipitationData())) return "시간별 강수 자료 일부 없음";
        int maximum = hours.stream().mapToInt(DailyWeatherDto::popChance).max().orElseThrow();
        return "확인된 " + hours.size() + "개 시각 강수확률 최대 " + maximum + "%";
    }

    public static DailyWeatherDto from(WeatherDto morning, WeatherDto afternoon, WeatherDto evening) {
        return from(morning, afternoon, evening, "오늘", morning.getDate());
    }

    public static DailyWeatherDto from(
            WeatherDto morning,
            WeatherDto afternoon,
            WeatherDto evening,
            String dayLabel,
            String forecastDate
    ) {
        return from(morning, afternoon, evening, dayLabel, forecastDate, Clock.systemUTC());
    }

    public static DailyWeatherDto from(
            WeatherDto morning,
            WeatherDto afternoon,
            WeatherDto evening,
            String dayLabel,
            String forecastDate,
            Clock clock
    ) {
        LocalTime now = LocalTime.now(clock.withZone(KOREA_ZONE));
        int currentHour = "오늘".equals(dayLabel) ? now.getHour() + (now.getMinute() == 0 ? 0 : 1) : 0;
        return fromAtHour(morning, afternoon, evening, currentHour, dayLabel, forecastDate);
    }

    static DailyWeatherDto fromAtHour(
            WeatherDto morning,
            WeatherDto afternoon,
            WeatherDto evening,
            int currentHour
    ) {
        return fromAtHour(morning, afternoon, evening, currentHour, "오늘", morning.getDate());
    }

    static DailyWeatherDto fromAtHour(
            WeatherDto morning,
            WeatherDto afternoon,
            WeatherDto evening,
            int currentHour,
            String dayLabel,
            String forecastDate
    ) {
        List<PeriodWeather> periods = List.of(
                new PeriodWeather("MORNING", "아침", 9, morning),
                new PeriodWeather("AFTERNOON", "점심", 12, afternoon),
                new PeriodWeather("EVENING", "저녁", 21, evening)
        );
        List<PeriodWeather> remainingPeriods = periods.stream()
                .filter(period -> period.hour() >= currentHour)
                .toList();
        PeriodWeather best = remainingPeriods.stream()
                .filter(period -> period.weather().canRecommend())
                .max((left, right) -> Integer.compare(
                        left.weather().getOutingScore(),
                        right.weather().getOutingScore()
                ))
                .orElse(null);

        return new DailyWeatherDto(
                morning,
                afternoon,
                evening,
                best == null ? "UNAVAILABLE" : best.code(),
                best == null ? (remainingPeriods.stream().anyMatch(p -> p.weather().hasCoreWeatherData())
                        ? "추천 보류" : "자료 부족") : best.label(),
                best == null ? -1 : best.weather().getOutingScore(),
                remainingPeriods.isEmpty() ? "오늘 남은 대표 예보가 없어요." : buildHeadline(best, periods, dayLabel),
                buildTemperatureTrend(morning, afternoon, evening),
                remainingPeriods.isEmpty() ? "남은 대표 시각 없음" : buildRainSummary(remainingPeriods),
                dayLabel,
                forecastDate, currentHour, List.of()
        );
    }

    public DailyWeatherDto withStylePreference(AgeGroup ageGroup, GenderType gender) {
        return withStylePreference(ageGroup, gender, TemperatureSensitivity.NONE, ActivityType.DAILY);
    }

    public DailyWeatherDto withStylePreference(
            AgeGroup ageGroup,
            GenderType gender,
            TemperatureSensitivity temperatureSensitivity,
            ActivityType activityType
    ) {
        return fromAtHour(
                morning.withStylePreference(ageGroup, gender, temperatureSensitivity, activityType),
                afternoon.withStylePreference(ageGroup, gender, temperatureSensitivity, activityType),
                evening.withStylePreference(ageGroup, gender, temperatureSensitivity, activityType),
                earliestHour, dayLabel, forecastDate
        ).withHours(hourlySource.stream().map(point -> point.toBuilder()
                .temperatureSensitivity(temperatureSensitivity).activityType(activityType).build()).toList());
    }

    private static String buildHeadline(PeriodWeather best, List<PeriodWeather> periods, String dayLabel) {
        if (best == null) return periods.stream().noneMatch(p -> p.weather().hasCoreWeatherData())
                ? dayLabel + " · 일부 예보가 없어 시간대 비교를 준비하지 못했어요."
                : dayLabel + " · 추천할 만한 대표 시간이 없어요.";
        return dayLabel + " " + best.label() + " " + best.hour() + "시 예보를 참고하세요.";
    }

    private static String buildTemperatureTrend(
            WeatherDto morning,
            WeatherDto afternoon,
            WeatherDto evening
    ) {
        return "아침 " + temperature(morning) + " → 점심 " + temperature(afternoon)
                + " → 저녁 " + temperature(evening);
    }

    private static String temperature(WeatherDto weather) {
        return weather.hasTemperatureData() ? weather.getTmp() + "°C" : "자료 없음";
    }

    private static String buildRainSummary(List<PeriodWeather> periods) {
        List<String> rainyPeriods = periods.stream()
                .filter(period -> popChance(period.weather()) >= 40
                        || hasPrecipitation(period.weather()))
                .map(period -> period.label() + " " + period.hour() + "시 "
                        + (hasPrecipitation(period.weather()) ? period.weather().getCondition() : "강수 가능성"))
                .toList();

        if (rainyPeriods.isEmpty()) {
            if (periods.stream().anyMatch(period -> !period.weather().hasPrecipitationData())) {
                return "일부 시간대의 강수 자료가 없어요. 외출 전 비 예보를 다시 확인하세요.";
            }
            return "확인된 대표 시각은 우산 부담이 낮아요.";
        }
        return String.join(", ", rainyPeriods) + " · 우산을 챙기세요.";
    }

    private static int popChance(WeatherDto weather) {
        try {
            return Integer.parseInt(weather.getPop());
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static boolean hasPrecipitation(WeatherDto weather) {
        return List.of("1", "2", "3", "4").contains(weather.getPty() == null ? "" : weather.getPty());
    }

    private record PeriodWeather(String code, String label, int hour, WeatherDto weather) {
    }
}
