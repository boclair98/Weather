package com.example.WebSideProject.service;

import com.example.WebSideProject.Enum.WeatherPeriod;
import com.example.WebSideProject.dto.LocationDto;
import com.example.WebSideProject.dto.RouteBriefingDto;
import com.example.WebSideProject.dto.WeatherDto;
import lombok.RequiredArgsConstructor;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RouteBriefingService {

    @Value("${route.kakao-mobility.rest-api-key:}")
    private String kakaoMobilityKey;

    @Value("${route.kakao-mobility.base-url:https://apis-navi.kakaomobility.com/v1}")
    private String kakaoMobilityBaseUrl;

    private final RestTemplate restTemplate;
    private final LocationService locationService;
    private final WeatherService weatherService;

    public RouteBriefingDto getBriefing(String originQuery, String destinationQuery, WeatherPeriod period,
                                         LocalDate targetDate, LocalTime departureTime, Integer durationMinutes) {
        return getBriefing(originQuery, destinationQuery, period, targetDate, departureTime, durationMinutes, null, null);
    }

    public RouteBriefingDto getBriefing(String originQuery, String destinationQuery, WeatherPeriod period,
                                         LocalDate targetDate, LocalTime departureTime, Integer durationMinutes,
                                         UUID originChoice, UUID destinationChoice) {
        if (originQuery == null || originQuery.isBlank()
                || destinationQuery == null || destinationQuery.isBlank()) {
            throw new IllegalArgumentException("출발지와 목적지를 모두 입력해주세요.");
        }
        if (originQuery.trim().length() > 100 || destinationQuery.trim().length() > 100) {
            throw new IllegalArgumentException("장소명은 각각 100자 이내로 입력해주세요.");
        }
        if (durationMinutes != null && (durationMinutes < 1 || durationMinutes > 1440)) {
            throw new IllegalArgumentException("예상 이동 시간은 1~1440분으로 입력해주세요.");
        }
        if (durationMinutes == null && (kakaoMobilityKey == null || kakaoMobilityKey.isBlank())) {
            throw new IllegalArgumentException("자동차 경로를 조회할 수 없어요. 예상 이동 시간을 분 단위로 입력해주세요.");
        }
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        LocalDateTime departure = LocalDateTime.of(targetDate == null ? today : targetDate,
                departureTime == null ? LocalTime.of(period.getTargetHour(), 0) : departureTime);
        if (departure.toLocalDate().isBefore(today) || departure.toLocalDate().isAfter(today.plusDays(2))) {
            throw new IllegalArgumentException("출발일은 오늘부터 모레까지 선택해주세요.");
        }
        LocationDto.Response origin = resolveLocation(originQuery, "출발지", originChoice);
        LocationDto.Response destination = resolveLocation(destinationQuery, "목적지", destinationChoice);
        RouteSummary route = durationMinutes != null
                ? new RouteSummary(null, durationMinutes * 60) : requestRoute(origin, destination);
        LocalDateTime arrival = departure.plusMinutes((route.durationSeconds() + 59) / 60);
        if (arrival.toLocalDate().isAfter(today.plusDays(2))) {
            throw new IllegalArgumentException("도착 예정일이 모레를 넘어요. 예보가 제공되는 날짜로 변경해주세요.");
        }
        WeatherDto originWeather = weatherService.getWeatherAt(
                origin.getNx(), origin.getNy(), searchableName(origin), departure);
        WeatherDto destinationWeather = weatherService.getWeatherAt(
                destination.getNx(), destination.getNy(), searchableName(destination), arrival);
        return RouteBriefingDto.from(origin, destination, route.distanceMeters(), route.durationSeconds(),
                originWeather, destinationWeather, departure, arrival);
    }

    private LocationDto.Response resolveLocation(String query, String label, UUID choice) {
        var matches = locationService.search(query);
        if (matches.isEmpty()) throw new IllegalArgumentException(label + " 검색 결과가 없습니다.");
        if (choice != null) {
            return matches.stream().filter(place -> choice.equals(place.getChoiceId())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(label + " 검색 결과가 바뀌었어요. 장소를 다시 선택해주세요."));
        }
        if (matches.stream().anyMatch(LocationDto.Response::isPartial)) {
            throw new IllegalArgumentException(label + " 검색 결과가 일부만 도착했어요. 목록에서 직접 선택하거나 다시 검색해주세요.");
        }
        String key = LocationService.searchKey(query);
        var exact = matches.stream().filter(place -> LocationService.searchKey(place.getLocationName()).equals(key)).toList();
        var regions = exact.stream().filter(place -> "REGION".equals(place.getKind())).toList();
        if (regions.size() == 1) return regions.get(0);
        if (exact.size() == 1) return exact.get(0);
        if (matches.size() == 1) return matches.get(0);
        throw new IllegalArgumentException(label + " 후보가 여러 곳이에요. 목록에서 한 곳을 선택해주세요.");
    }

    private RouteSummary requestRoute(LocationDto.Response origin, LocationDto.Response destination) {
        URI uri = UriComponentsBuilder.fromUriString(kakaoMobilityBaseUrl + "/directions")
                .queryParam("origin", origin.getLongitude() + "," + origin.getLatitude())
                .queryParam("destination", destination.getLongitude() + "," + destination.getLatitude())
                .queryParam("summary", true)
                .build(true)
                .toUri();

        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, "KakaoAK " + kakaoMobilityKey);
        String response = restTemplate.exchange(
                uri,
                HttpMethod.GET,
                new HttpEntity<>(headers),
                String.class
        ).getBody();
        JSONObject json = new JSONObject(response == null ? "{}" : response);
        JSONArray routes = json.optJSONArray("routes");
        if (routes == null || routes.isEmpty()) {
            throw new IllegalArgumentException("선택한 두 장소 사이의 자동차 경로를 찾지 못했습니다.");
        }
        JSONObject summary = routes.getJSONObject(0).optJSONObject("summary");
        if (summary == null || summary.optInt("duration") <= 0 || summary.optInt("distance") < 0) {
            throw new IllegalArgumentException("경로를 확인할 수 없어요. 예상 이동 시간을 직접 입력해주세요.");
        }
        return new RouteSummary(summary.getInt("distance"), summary.getInt("duration"));
    }

    private String searchableName(LocationDto.Response location) {
        String region = location.getRegionName();
        return region == null || region.isBlank() || region.equals(location.getLocationName())
                ? location.getLocationName()
                : location.getLocationName() + " · " + region;
    }

    private record RouteSummary(Integer distanceMeters, int durationSeconds) {
    }
}
