package com.example.WebSideProject.dto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CurrentWeatherDtoTest {

    @Test
    void summarizesObservedRainAndApparentTemperature() {
        CurrentWeatherDto weather = CurrentWeatherDto.of(
                "강남역", "2026-08-13T14:00+09:00", 30.0, 80, 2.0, "1.2", "비"
        );

        assertThat(weather.headline()).isEqualTo("비 관측 중").doesNotContain("30", "체감");
        assertThat(weather.advice()).contains("우산");
        assertThat(weather.sourceName()).isEqualTo("기상청 초단기실황");
        assertThat(weather.fallback()).isFalse();
    }

    @Test
    void windAndPrecipitationFavorWaterproofClothing() {
        for (String precipitation : java.util.List.of("비", "눈", "비 또는 눈")) {
            var conditions = CurrentWeatherDto.of(
                    "서울", "2026-12-25T11:00+09:00", 2, 65, 8.0, "1.2", precipitation
            );
            assertThat(conditions.advice()).contains("방수 겉옷").doesNotContain("우산");
        }
    }

    @Test
    void keepsTheCurrentWeatherHeadlineSeparateFromTemperatureAndFeelsLike() {
        CurrentWeatherDto weather = CurrentWeatherDto.of(
                "을지로3가역", "2026-08-13T14:00+09:00", 22.8, 33, 1.3, "0", "없음"
        );

        assertThat(weather.headline()).isEqualTo("강수 현상 없음");
        assertThat(weather.headline()).doesNotContain("22.8", "체감", "°C");
    }

    @Test
    void calculatesAColderApparentTemperatureWhenWindIsStrong() {
        int calm = CurrentWeatherDto.calculateApparentTemperature(8.0, 55, 0.0);
        int windy = CurrentWeatherDto.calculateApparentTemperature(8.0, 55, 9.0);

        assertThat(windy).isLessThan(calm);
    }

    @Test
    void fallbackIsClearlyMarkedWithoutChangingObservation() {
        CurrentWeatherDto fallback = CurrentWeatherDto.of(
                "서울", "2026-08-13T14:00+09:00", 24.0, 50, 1.0, "0", "없음"
        ).asFallback();

        assertThat(fallback.fallback()).isTrue();
        assertThat(fallback.advice()).contains("마지막으로 확인된 관측", "최신 자료");
        assertThat(fallback.observedAt()).isEqualTo("2026-08-13T14:00+09:00");
        assertThat(fallback.temperature()).isEqualTo(24.0);
    }

    @Test
    void absentPrecipitationFieldsRemainUnknown() {
        var weather = CurrentWeatherDto.of("서울", "2026-10-25T12:00+09:00", 20, 50, 1, null, null);
        assertThat(weather.oneHourPrecipitation()).isEqualTo("-");
        assertThat(weather.precipitationType()).isEqualTo("정보 없음");
        assertThat(weather.headline()).isEqualTo("강수 관측 정보 없음");
        assertThat(weather.advice()).contains("자료가 없어요");
    }
}
