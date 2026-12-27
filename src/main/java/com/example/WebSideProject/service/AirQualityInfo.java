package com.example.WebSideProject.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;

import static com.example.WebSideProject.service.AirStationDirectory.Basis;
import static com.example.WebSideProject.service.AirStationDirectory.Match;

/** Cached province readings are immutable. Select a station again for each requested address. */
record AirQualityInfo(Reading reading, Match station) {
    record Reading(String name, String pm10Value, String pm10Grade, String pm25Value, String pm25Grade,
                   OffsetDateTime time, Instant collectedAt) {
        String observedAt() { return time == null ? "-" : time.toString(); }
        boolean hasTime(Instant now) {
            // A timestamp in the future at collection cannot become valid by aging in the cache.
            return time != null && !time.toInstant().isAfter(collectedAt) && !time.toInstant().isAfter(now);
        }
        int values() { return ("-".equals(pm10Value) ? 0 : 1) + ("-".equals(pm25Value) ? 0 : 1); }
        int grades() { return (pm10Grade.isBlank() ? 0 : 1) + (pm25Grade.isBlank() ? 0 : 1); }
    }

    static AirQualityInfo empty() {
        return new AirQualityInfo(new Reading("-", "-", "", "-", "", null, Instant.MIN), new Match(Basis.UNAVAILABLE, ""));
    }

    static AirQualityInfo select(List<Reading> readings, WeatherArea area, Instant now) {
        // Never trade a matching local station for an unrelated recent reading.
        var order = Comparator.comparing((AirQualityInfo info) -> info.station.basis())
                .thenComparing(info -> info.reading.hasTime(now) && info.reading.values() > 0)
                .thenComparing(info -> info.reading.hasTime(now) ? info.reading.time.toInstant() : Instant.MIN)
                .thenComparingInt(info -> info.reading.values())
                .thenComparingInt(info -> info.reading.grades())
                .thenComparing(info -> info.reading.name, Comparator.reverseOrder());
        return readings.stream()
                .map(row -> new AirQualityInfo(row, AirStationDirectory.match(area, row.name)))
                .max(order).orElseGet(AirQualityInfo::empty);
    }

    String status(Instant now, LocalDate today, LocalDate forecastDate) {
        if (station.basis() == Basis.UNAVAILABLE) return "UNAVAILABLE";
        if (!reading.hasTime(now)) return "UNKNOWN_TIME";
        if (Duration.between(reading.time.toInstant(), now).compareTo(Duration.ofHours(2)) > 0) return "DELAYED";
        if (!forecastDate.equals(today)) return "OBSERVATION_ONLY";
        return reading.grades() < 2 ? "PARTIAL" : "CURRENT";
    }
}
