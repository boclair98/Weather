package com.example.WebSideProject.service;

import com.example.WebSideProject.dto.LocationDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Comparator;

@Service
@Slf4j
@RequiredArgsConstructor
public class LocationService {

    private static final int KAKAO_RESULT_SIZE = 15;
    private static final List<FallbackLocation> FALLBACK_LOCATIONS = List.of(
            new FallbackLocation("서울특별시 중구", 37.5665, 126.9780, "서울", "시청", "중구"),
            new FallbackLocation("강남역", 37.4979, 127.0276, "강남", "강남역"),
            new FallbackLocation("홍대입구역", 37.5572, 126.9245, "홍대", "홍대입구"),
            new FallbackLocation("인천광역시 연수구 송도", 37.3827, 126.6561, "인천", "송도"),
            new FallbackLocation("수원시 팔달구", 37.2636, 127.0286, "수원", "팔달"),
            new FallbackLocation("춘천시", 37.8813, 127.7300, "춘천"),
            new FallbackLocation("청주시 상당구", 36.6357, 127.4917, "청주"),
            new FallbackLocation("대전광역시 유성구", 36.361653, 127.356589, "대전", "유성", "대전유성구"),
            new FallbackLocation("세종특별자치시", 36.4800, 127.2890, "세종"),
            new FallbackLocation("전주시 완산구 한옥마을", 35.8150, 127.1531, "전주", "한옥마을"),
            new FallbackLocation("광주광역시 동구 충장로", 35.1461, 126.9200, "광주", "충장"),
            new FallbackLocation("대구광역시 중구 동성로", 35.8691, 128.5976, "대구", "동성"),
            new FallbackLocation("부산광역시 해운대구", 35.1631, 129.1635, "부산", "해운대"),
            new FallbackLocation("울산광역시 남구", 35.5384, 129.3114, "울산", "남구"),
            new FallbackLocation("창원시 성산구", 35.2280, 128.6811, "창원", "성산"),
            new FallbackLocation("제주특별자치도 제주시", 33.4996, 126.5312, "제주", "제주시")
    );

    @Value("${location.kakao.rest-api-key:}")
    private String kakaoRestApiKey;

    @Value("${location.kakao.base-url:https://dapi.kakao.com/v2/local}")
    private String localBaseUrl = "https://dapi.kakao.com/v2/local";

    private final RestTemplate restTemplate;
    private final ProviderReads reads;

    @Cacheable(
            cacheNames = "locations",
            key = "#query == null ? '' : #query.trim().toLowerCase()",
            condition = "#query != null && !#query.isBlank()",
            unless = "#result.isEmpty() || #result[0].localFallback || #result[0].partial"
    )
    public List<LocationDto.Response> search(String query) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("검색할 지역명을 입력해주세요.");
        }
        String normalizedQuery = query.trim();
        if (normalizedQuery.length() > 100) {
            throw new IllegalArgumentException("지역 검색어는 100자 이내로 입력해주세요.");
        }
        if (kakaoRestApiKey == null || kakaoRestApiKey.isBlank()) {
            return searchFallback(normalizedQuery);
        }

        // Neither provider response decides the order. A successful address match must
        // survive keyword failure, and vice versa. Partial responses are not cached.
        var addresses = reads.start("kakao-address",
                () -> requestKakao(localBaseUrl + "/search/address.json", normalizedQuery), null);
        var keywords = reads.start("kakao-keyword",
                () -> requestKakao(localBaseUrl + "/search/keyword.json", normalizedQuery), null);
        var addressList = addresses.join();
        var keywordList = keywords.join();
        boolean failed = addressList == null || keywordList == null;
        List<LocationDto.Response> results = new ArrayList<>();
        if (addressList != null) results.addAll(addressList);
        if (keywordList != null) results.addAll(keywordList);
        String key = searchKey(normalizedQuery);
        if (results.stream().noneMatch(r -> isExactRegion(r, key))) {
            searchFallback(normalizedQuery).stream()
                    .filter(r -> isExactRegion(r, key))
                    .forEach(results::add);
        }
        if (results.isEmpty() && failed) {
            throw new IllegalStateException("지역 검색에 연결하지 못했어요. 잠시 후 다시 검색해 주세요.");
        }
        results.sort(Comparator.comparingInt(r -> isExactRegion(r, key) ? 0
                : searchKey(r.getLocationName()).equals(key) ? 1
                : "REGION".equals(r.getKind()) ? 2 : 3));
        var unique = new LinkedHashMap<String, LocationDto.Response>();
        for (var result : results) {
            String name = searchKey(result.getLocationName());
            String identity = "REGION".equals(result.getKind()) ? name
                    : name + "|" + searchKey(result.getRegionName());
            unique.putIfAbsent(identity, result);
        }
        return unique.values().stream().limit(KAKAO_RESULT_SIZE)
                .map(place -> failed ? place.toBuilder().partial(true).build() : place).toList();
    }

    private static boolean isExactRegion(LocationDto.Response result, String query) {
        return "REGION".equals(result.getKind()) && searchKey(result.getLocationName()).equals(query);
    }

    static String searchKey(String input) {
        return input.toLowerCase(Locale.ROOT).replaceAll("\\s+", "")
                .replaceFirst("^(서울|부산|인천|대구|대전|광주|울산|세종|제주|강원|전북)(특별자치시|특별자치도|특별시|광역시)", "$1")
                .replaceFirst("^경기도", "경기")
                .replaceFirst("^충청([남북])도", "충$1")
                .replaceFirst("^경상([남북])도", "경$1").replaceFirst("^전라([남북])도", "전$1");
    }

    public LocationDto.Response resolveCoordinates(double latitude, double longitude) {
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude)
                || latitude < 33.0 || latitude > 39.5
                || longitude < 124.0 || longitude > 132.0) {
            throw new IllegalArgumentException("대한민국 범위의 위치 정보만 사용할 수 있습니다.");
        }

        Grid grid = convertToGrid(latitude, longitude);
        return LocationDto.Response.builder()
                .locationName("현재 위치")
                .regionName(regionAt(latitude, longitude))
                .kind("GPS")
                .latitude(latitude)
                .longitude(longitude)
                .nx(grid.nx())
                .ny(grid.ny())
                .build();
    }

    private String regionAt(double latitude, double longitude) {
        if (kakaoRestApiKey == null || kakaoRestApiKey.isBlank()) return "현재 위치";
        try {
            URI uri = UriComponentsBuilder.fromUriString(localBaseUrl + "/geo/coord2regioncode.json")
                    .queryParam("x", longitude).queryParam("y", latitude).build().toUri();
            JSONArray regions = new JSONObject(fetch(uri)).getJSONArray("documents");
            for (int index = 0; index < regions.length(); index++) {
                JSONObject area = regions.getJSONObject(index);
                if ("H".equals(area.optString("region_type")) && !area.optString("address_name").isBlank()) {
                    return area.optString("address_name");
                }
            }
        } catch (RuntimeException ex) {
            log.warn("현재 위치의 행정구역을 확인하지 못했습니다.");
        }
        return "현재 위치";
    }

    private List<LocationDto.Response> requestKakao(String url, String query) {
        URI uri = UriComponentsBuilder.fromUriString(url)
                .queryParam("query", query)
                .queryParam("size", KAKAO_RESULT_SIZE)
                .build()
                .encode()
                .toUri();

        return parseKakaoResponse(fetch(uri));
    }

    private String fetch(URI uri) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.AUTHORIZATION, "KakaoAK " + kakaoRestApiKey);

        return restTemplate.exchange(
                uri,
                HttpMethod.GET,
                new HttpEntity<>(headers),
                String.class
        ).getBody();
    }

    private List<LocationDto.Response> parseKakaoResponse(String response) {
        if (response == null || response.isBlank()) throw new IllegalStateException("지역 검색 응답이 비어 있습니다.");
        JSONArray documents = new JSONObject(response).getJSONArray("documents");
        List<LocationDto.Response> results = new ArrayList<>();

        for (int i = 0; i < documents.length(); i++) {
            JSONObject item = documents.optJSONObject(i);
            if (item == null) {
                continue;
            }
            try {
                double longitude = Double.parseDouble(item.optString("x"));
                double latitude = Double.parseDouble(item.optString("y"));
                if (!Double.isFinite(longitude) || !Double.isFinite(latitude)
                        || item.optString("place_name").isBlank() && item.optString("address_name").isBlank()) continue;
                Grid grid = convertToGrid(latitude, longitude);
                if (grid.nx() < 1 || grid.nx() > 149 || grid.ny() < 1 || grid.ny() > 253) continue;

                results.add(LocationDto.Response.builder()
                        .kind("REGION".equals(item.optString("address_type")) ? "REGION"
                                : item.optString("place_name").isBlank() ? "ADDRESS"
                                : "SW8".equals(item.optString("category_group_code"))
                                || item.optString("category_name").contains("기차역") ? "STATION" : "PLACE")
                        .locationName(getLocationName(item))
                        .regionName(getRegionName(item))
                        .latitude(latitude)
                        .longitude(longitude)
                        .nx(grid.nx())
                        .ny(grid.ny())
                        .build());
            } catch (NumberFormatException ignored) {
                log.debug("Skipping Kakao location result without valid coordinates");
            }
        }

        if (documents.length() > 0 && results.isEmpty()) {
            throw new IllegalStateException("좌표가 있는 국내 지역 자료를 확인할 수 없습니다.");
        }
        return results;
    }

    private String getLocationName(JSONObject item) {
        String placeName = item.optString("place_name");
        if (!placeName.isBlank()) {
            return placeName;
        }
        String addressName = item.optString("address_name");
        if (!addressName.isBlank()) {
            return addressName;
        }
        return "선택 위치";
    }

    private String getRegionName(JSONObject item) {
        String roadAddress = item.optString("road_address_name");
        if (!roadAddress.isBlank()) return roadAddress;
        String address = item.optString("address_name");
        return address.isBlank() ? getLocationName(item) : address;
    }

    private List<LocationDto.Response> searchFallback(String query) {
        String normalized = query.replaceAll("\\s+", "").trim().toLowerCase(Locale.ROOT);
        return FALLBACK_LOCATIONS.stream()
                .filter(location -> location.matches(normalized))
                .limit(KAKAO_RESULT_SIZE)
                .map(location -> {
                    Grid grid = convertToGrid(location.latitude(), location.longitude());
                    return LocationDto.Response.builder()
                            .locationName(location.name())
                            .kind(location.name().endsWith("역") ? "STATION"
                                    : location.name().matches(".*[시군구동]$") ? "REGION" : "PLACE")
                            .localFallback(true)
                            .regionName(location.name())
                            .latitude(location.latitude())
                            .longitude(location.longitude())
                            .nx(grid.nx())
                            .ny(grid.ny())
                            .build();
                })
                .toList();
    }

    private Grid convertToGrid(double latitude, double longitude) {
        double earthRadius = 6371.00877;
        double grid = 5.0;
        double slat1 = 30.0;
        double slat2 = 60.0;
        double olon = 126.0;
        double olat = 38.0;
        double xo = 43;
        double yo = 136;
        double degToRad = Math.PI / 180.0;

        double re = earthRadius / grid;
        double slat1Rad = slat1 * degToRad;
        double slat2Rad = slat2 * degToRad;
        double olonRad = olon * degToRad;
        double olatRad = olat * degToRad;

        double sn = Math.tan(Math.PI * 0.25 + slat2Rad * 0.5) / Math.tan(Math.PI * 0.25 + slat1Rad * 0.5);
        sn = Math.log(Math.cos(slat1Rad) / Math.cos(slat2Rad)) / Math.log(sn);
        double sf = Math.tan(Math.PI * 0.25 + slat1Rad * 0.5);
        sf = Math.pow(sf, sn) * Math.cos(slat1Rad) / sn;
        double ro = Math.tan(Math.PI * 0.25 + olatRad * 0.5);
        ro = re * sf / Math.pow(ro, sn);

        double ra = Math.tan(Math.PI * 0.25 + latitude * degToRad * 0.5);
        ra = re * sf / Math.pow(ra, sn);
        double theta = longitude * degToRad - olonRad;
        if (theta > Math.PI) theta -= 2.0 * Math.PI;
        if (theta < -Math.PI) theta += 2.0 * Math.PI;
        theta *= sn;

        int nx = (int) Math.floor(ra * Math.sin(theta) + xo + 0.5);
        int ny = (int) Math.floor(ro - ra * Math.cos(theta) + yo + 0.5);
        return new Grid(nx, ny);
    }

    private record Grid(int nx, int ny) {
    }

    private record FallbackLocation(String name, double latitude, double longitude, String... aliases) {
        private boolean matches(String query) {
            String normalizedName = name.toLowerCase(Locale.ROOT);
            if (searchKey(normalizedName).contains(searchKey(query))) {
                return true;
            }
            for (String alias : aliases) {
                if (alias.toLowerCase(Locale.ROOT).contains(query)) {
                    return true;
                }
            }
            return false;
        }
    }
}
