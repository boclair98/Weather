package com.example.WebSideProject.service;

import java.util.List;

import com.example.WebSideProject.dto.LocationDto;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocationServiceTest {

    private final LocationService locationService = new LocationService(null, TestProviderReads.direct());

    @Test
    void convertsSeoulCoordinatesToKmaGrid() {
        LocationDto.Response response = locationService.resolveCoordinates(37.5665, 126.9780);

        assertThat(response.getLocationName()).isEqualTo("현재 위치");
        assertThat(response.getNx()).isEqualTo(60);
        assertThat(response.getNy()).isEqualTo(127);
    }

    @Test
    void addressSearchPrioritizesAdministrationAndRemovesDuplicatePlaces() {
        var http = new org.springframework.web.client.RestTemplate();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(http).build();
        var service = new LocationService(http, TestProviderReads.direct());
        org.springframework.test.util.ReflectionTestUtils.setField(service, "kakaoRestApiKey", "test-only");
        server.expect(request -> assertThat(request.getURI().getPath()).endsWith("address.json"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("""
                {"documents":[
                  {"address_name":"대전광역시 유성구","address_type":"REGION","x":"127.35","y":"36.36"},
                  {"address_name":"대전 유성구 대학로 211","address_type":"ROAD_ADDR","x":"127.35","y":"36.36"}
                ]}
                """, org.springframework.http.MediaType.APPLICATION_JSON));
        server.expect(request -> assertThat(request.getURI().getPath()).endsWith("keyword.json"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("""
                {"documents":[
                  {"place_name":"온천탕","address_name":"대전 유성구","x":"127.35","y":"36.36"},
                  {"place_name":"온천탕","address_name":"대전 유성구","x":"127.35","y":"36.36"},
                  {"place_name":"유성온천역","category_group_code":"SW8","address_name":"대전 유성구","x":"127.35","y":"36.36"}
                ]}
                """, org.springframework.http.MediaType.APPLICATION_JSON));
        var matches = service.search("대전 유성구");
        assertThat(matches.get(0).getLocationName()).isEqualTo("대전광역시 유성구");
        assertThat(matches).extracting(LocationDto.Response::getKind)
                .containsExactly("REGION", "ADDRESS", "PLACE", "STATION");
        server.verify();
        assertThat(locationService.search("대전 유성구").get(0).getKind()).isEqualTo("REGION");
    }

    @Test
    void rejectsCoordinatesOutsideKorea() {
        assertThatThrownBy(() -> locationService.resolveCoordinates(35.6762, 139.6503))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("대한민국");
    }

    @Test
    void returnsFallbackSuggestionsWhenKakaoKeyIsNotConfigured() {
        assertThat(locationService.search("강남역"))
                .singleElement()
                .satisfies(result -> {
                    assertThat(result.getLocationName()).isEqualTo("강남역");
                    assertThat(result.getNx()).isPositive();
                    assertThat(result.getNy()).isPositive();
                });
    }
    @Test
    void aMalformedEmptySourceIsNotCachedAsACompleteSearch() {
        for (String body : List.of("", "{}", "{\"documents\":[{}]}")) {
            var client = new org.springframework.web.client.RestTemplate();
            var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(client).build();
            var service = new LocationService(client, TestProviderReads.direct());
            org.springframework.test.util.ReflectionTestUtils.setField(service,"kakaoRestApiKey","test-only");
            server.expect(req -> {}).andRespond(org.springframework.test.web.client.response.MockRestResponseCreators
                    .withSuccess(body, org.springframework.http.MediaType.APPLICATION_JSON));
            server.expect(req -> {}).andRespond(org.springframework.test.web.client.response.MockRestResponseCreators
                    .withSuccess("""
                    {"documents":[{"place_name":"중앙역","address_name":"경기 안산시","x":"126.83","y":"37.31"}]}
                    """, org.springframework.http.MediaType.APPLICATION_JSON));
            assertThat(service.search("중앙역")).singleElement().satisfies(candidate -> assertThat(candidate.isPartial()).isTrue());
            server.verify();
        }
    }

    @Test
    void partialSearchKeepsWorkingEndpointAndMarksItsResultsForRetry() {
        var rest = new org.springframework.web.client.RestTemplate();
        var server = org.springframework.test.web.client.MockRestServiceServer.bindTo(rest).build();
        var service = new LocationService(rest, TestProviderReads.direct());
        org.springframework.test.util.ReflectionTestUtils.setField(service,"kakaoRestApiKey","test-only");
        server.expect(req -> assertThat(req.getURI().getPath()).endsWith("address.json"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withServerError());
        server.expect(req -> assertThat(req.getURI().getPath()).endsWith("keyword.json"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess("""
                {"documents":[{"place_name":"유성온천역","address_name":"대전 유성구","category_group_code":"SW8",
                               "x":"127.35","y":"36.36"}]}
                """,org.springframework.http.MediaType.APPLICATION_JSON));
        var matches = service.search("유성온천역");
        assertThat(matches).singleElement().satisfies(item -> {
            assertThat(item.isPartial()).isTrue();
            assertThat(item.getKind()).isEqualTo("STATION");
        });
        server.verify();
    }
}
