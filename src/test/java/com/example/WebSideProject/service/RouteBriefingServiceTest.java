package com.example.WebSideProject.service;

import com.example.WebSideProject.Enum.WeatherPeriod;
import com.example.WebSideProject.dto.LocationDto;
import com.example.WebSideProject.dto.WeatherDto;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RouteBriefingServiceTest {
    @Test void coldAtBothEndsNeverResultsInAReassuringChecklist() {
        var cold = WeatherDto.builder().tmp("-11").reh("50").wsd("1").sky("1").pty("0").pop("0").build();
        var route = com.example.WebSideProject.dto.RouteBriefingDto.from(
                null, null, 1000, 800, cold, cold.toBuilder().tmp("-10").build());
        assertThat(route.headline()).doesNotContain("무난");
        assertThat(route.checklist()).contains("출발지 · 강한 추위", "목적지 · 강한 추위");
        assertThat(String.join(" ", route.checklist())).doesNotContain("변수가 적어요");
    }

    @Test void partialOrAmbiguousPlaceSearchRequiresAnExplicitChoiceAndRevalidatesIt() {
        var locations = mock(LocationService.class);
        var weather = mock(WeatherService.class);
        var service = new RouteBriefingService(null, locations, weather);
        var today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        var a = LocationDto.Response.builder().locationName("중앙역").regionName("경기 안산시").nx(57).ny(121).build();
        var b = a.toBuilder().regionName("부산 중구").nx(97).ny(74).build();
        when(locations.search("중앙역")).thenReturn(List.of(b,a));
        when(locations.search("서울역")).thenReturn(List.of(LocationDto.Response.builder()
                .locationName("서울역").nx(60).ny(127).build()));
        assertThatThrownBy(() -> service.getBriefing("중앙역","서울역",WeatherPeriod.MORNING,today,null,60))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("여러 곳");
        when(locations.search("중앙역")).thenReturn(List.of(a.toBuilder().partial(true).build()));
        assertThatThrownBy(() -> service.getBriefing("중앙역","서울역",WeatherPeriod.MORNING,today,null,60))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("일부");
        assertThatThrownBy(() -> service.getBriefing("중앙역","서울역",WeatherPeriod.MORNING,today,null,60,b.getChoiceId(),null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("다시 선택");
        verifyNoInteractions(weather);
        when(weather.getWeatherAt(anyInt(),anyInt(),anyString(),any())).thenReturn(WeatherDto.builder().tmp("14").build());
        var result = service.getBriefing("중앙역","서울역",WeatherPeriod.MORNING,today,null,60,a.getChoiceId(),null);
        assertThat(result.origin().getRegionName()).isEqualTo("경기 안산시");
    }

    @Test void comparesTheCorrectDatesOnEitherSideOfMidnight() {
        var locations = mock(LocationService.class);
        var weather = mock(WeatherService.class);
        var service = new RouteBriefingService(null, locations, weather);
        var today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        var departure = today.atTime(23, 45);
        var arrival = today.plusDays(1).atTime(0, 30);
        var from = LocationDto.Response.builder().locationName("대전 유성구").nx(67).ny(101).build();
        var to = LocationDto.Response.builder().locationName("세종").nx(66).ny(103).build();
        when(locations.search("대전 유성구")).thenReturn(List.of(from));
        when(locations.search("세종")).thenReturn(List.of(to));
        when(weather.getWeatherAt(67,101,"대전 유성구", departure)).thenReturn(WeatherDto.builder().pop("10").build());
        when(weather.getWeatherAt(66,103,"세종", arrival)).thenReturn(WeatherDto.builder().pop("70").pty("3").sky("4").build());
        var result = service.getBriefing("대전 유성구", "세종", WeatherPeriod.MORNING, today, departure.toLocalTime(), 45);
        assertThat(result.arrivalAt()).isEqualTo(arrival);
        assertThat(result.originWeather().getPop()).isEqualTo("10");
        assertThat(result.destinationWeather().getCondition()).isEqualTo("흐림 · 눈");
        assertThat(result.distanceMeters()).isNull();
        assertThatThrownBy(() -> service.getBriefing("대전 유성구", "세종", WeatherPeriod.MORNING,
                today.plusDays(2), departure.toLocalTime(), 45)).isInstanceOf(IllegalArgumentException.class);
    }
}
