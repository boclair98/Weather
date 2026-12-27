package com.example.WebSideProject.dto;

import java.util.List;

/**
 * A decision-oriented forecast that compares possible departure windows around a user's schedule.
 */
public record WeatherDecisionDto(
        String locationName,
        String targetDate,
        String requestedStart,
        String recommendedStart,
        String recommendedEnd,
        int durationMinutes,
        int shiftMinutes,
        int requestedScore,
        int recommendedScore,
        int improvementPoints,
        String headline,
        String rationale,
        List<String> packingChecklist,
        List<WindowCandidate> candidates,
        ForecastProvenanceDto provenance
) {
    public record WindowCandidate(
            String start,
            String end,
            int score,
            String scoreLabel,
            int precipitationProbability,
            String precipitation,
            int temperature,
            double windSpeed,
            boolean recommended,
            String condition,
            String holdReason,
            Integer apparentTemperature,
            ScoreBasis scoreBasis,
            List<WarningReport.Alert> warnings
    ) {
    }

    /** Factors of the lowest-scoring forecast hour, which may be on the following day. */
    public record ScoreBasis(
            String forecastAt,
            int base,
            int floor,
            List<WeatherRiskFactorDto> factors,
            AirObservation airObservation
    ) {
    }

    public record AirObservation(String stationLabel, String observedAt) {}
}
