package com.example.WebSideProject.dto;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Collectors;

/** The bulletin timestamp, snapshot reference, and the start of an individual alert are distinct. */
public record WarningReport(
        String status, String region, String fetchedAt, String bulletinAt, String referenceAt,
        List<Alert> alerts
) {
    public static final String SOURCE = "https://www.weather.go.kr/w/special-report/overall.do";

    public String getSourceUrl() {
        return SOURCE;
    }

    public static WarningReport unavailable(String region) {
        return new WarningReport(region.isBlank() ? "UNKNOWN_REGION" : "UNAVAILABLE",
                region, null, null, null, List.of());
    }

    public record Alert(String title, String area, boolean confirmed, String announcedAt,
                        String effectiveAt, String appliesFrom, String endsAt) {
        public boolean overlaps(LocalDateTime start, LocalDateTime end) {
            return (appliesFrom == null || local(appliesFrom).isBefore(end))
                    && (endsAt == null || local(endsAt).isAfter(start));
        }

        private static LocalDateTime local(String time) {
            return java.time.OffsetDateTime.parse(time).withOffsetSameInstant(ZoneOffset.ofHours(9)).toLocalDateTime();
        }
    }

    public String titlesAt(LocalDateTime start, LocalDateTime end) {
        String names = alerts.stream().filter(alert -> alert.overlaps(start, end))
                .map(alert -> alert.title() + (alert.confirmed() ? "" : " (세부 구역 확인 필요)"))
                .distinct().collect(Collectors.joining(" · "));
        return names.isBlank() ? "-" : names;
    }
}
