package com.example.WebSideProject.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public record RouteBriefingDto(
        LocationDto.Response origin,
        LocationDto.Response destination,
        Integer distanceMeters,
        int durationMinutes,
        String distanceLabel,
        String durationLabel,
        String headline,
        List<String> checklist,
        WeatherDto originWeather,
        WeatherDto destinationWeather,
        LocalDateTime departureAt,
        LocalDateTime arrivalAt
) {
    public static RouteBriefingDto from(
            LocationDto.Response origin,
            LocationDto.Response destination,
            int distanceMeters,
            int durationSeconds,
            WeatherDto originWeather,
            WeatherDto destinationWeather
    ) {
        return from(origin, destination, distanceMeters, durationSeconds, originWeather, destinationWeather, null, null);
    }

    public static RouteBriefingDto from(
            LocationDto.Response origin, LocationDto.Response destination, Integer distanceMeters, int durationSeconds,
            WeatherDto originWeather, WeatherDto destinationWeather, LocalDateTime departureAt, LocalDateTime arrivalAt
    ) {
        int durationMinutes = Math.max(1, (int) Math.ceil(durationSeconds / 60.0));
        List<String> checklist = new ArrayList<>();
        if (!originWeather.canRecommend()) checklist.add("출발지 · " + originWeather.getHoldReason());
        if (!destinationWeather.canRecommend()) checklist.add("목적지 · " + destinationWeather.getHoldReason());
        if (originWeather.isRainRisk() || destinationWeather.isRainRisk()) {
            boolean drivingRain = (originWeather.isRainRisk() && originWeather.isWindRisk())
                    || (destinationWeather.isRainRisk() && destinationWeather.isWindRisk());
            checklist.add(drivingRain
                    ? "비바람에 대비해 방수 겉옷과 미끄럽지 않은 신발을 준비하세요."
                    : "비나 눈에 대비해 우산과 미끄럽지 않은 신발을 준비하세요.");
        }
        if (destinationWeather.isAirQualityRisk()) {
            checklist.add("목적지 대기질이 좋지 않아 마스크를 권장해요.");
        }
        if (destinationWeather.isUvRisk()) {
            checklist.add("도착 후 자외선이 강해 선크림과 모자를 준비하세요.");
        }
        if (destinationWeather.isPollenRisk()) {
            checklist.add("목적지 꽃가루 위험이 높아 민감군은 마스크를 준비하세요.");
        }
        Integer originTemperature = parseTemperature(originWeather);
        Integer destinationTemperature = parseTemperature(destinationWeather);
        if (originTemperature != null && destinationTemperature != null) {
            int temperatureGap = Math.abs(originTemperature - destinationTemperature);
            if (temperatureGap >= 4) {
                checklist.add("확인된 출발지와 목적지의 기온 차가 " + temperatureGap + "°C예요. 추운 쪽 기온에 맞춰 겹쳐 입으세요.");
            }
        } else {
            checklist.add("일부 지역의 기온 자료가 없어 기온 차를 비교하지 못했어요. 이동 전 최신 기온을 확인하세요.");
        }
        if (!originWeather.hasPrecipitationData() || !destinationWeather.hasPrecipitationData()) {
            checklist.add("일부 지역의 강수 자료가 부족해요. 이동 전 비나 눈 예보를 다시 확인하세요.");
        }
        boolean complete = originWeather.hasCoreWeatherData() && destinationWeather.hasCoreWeatherData();
        if (checklist.isEmpty()) {
            checklist.add(complete && originWeather.canRecommend() && destinationWeather.canRecommend() ? "확인된 예보에서는 큰 날씨 변수가 적어요. 출발 전 최신 예보도 확인하세요."
                    : "일부 날씨 자료가 없어 판단하기 어려워요. 출발 전 최신 예보를 확인하세요.");
        }

        String headline = !complete ? "일부 날씨 자료가 부족해요. 이동 전 최신 예보를 확인하세요."
                : destinationWeather.canRecommend() && originWeather.canRecommend()
                    ? "확인된 예보에서는 이동이 무난해요. 출발지와 도착지 예보를 확인하세요."
                    : "출발지와 도착지의 유의 사항을 확인하세요.";
        return new RouteBriefingDto(
                origin,
                destination,
                distanceMeters,
                durationMinutes,
                distanceMeters == null ? "이동 시간 직접 입력" : formatDistance(distanceMeters),
                formatDuration(durationMinutes),
                headline,
                List.copyOf(checklist),
                originWeather,
                destinationWeather,
                departureAt,
                arrivalAt
        );
    }

    private static String formatDistance(int meters) {
        if (meters < 1000) return meters + "m";
        return String.format("%.1fkm", meters / 1000.0);
    }

    private static String formatDuration(int minutes) {
        if (minutes < 60) return minutes + "분";
        return (minutes / 60) + "시간 " + (minutes % 60) + "분";
    }

    private static Integer parseTemperature(WeatherDto weather) {
        return weather.hasTemperatureData() ? Integer.parseInt(weather.getTmp()) : null;
    }
}
