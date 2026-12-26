package com.example.WebSideProject.dto;

import java.time.LocalDateTime;
import java.util.Map;
import com.fasterxml.jackson.annotation.JsonIgnore;

public record SafetyInsightDto(
        int uvIndex,
        String pollenType,
        int pollenRiskLevel,
        String weatherWarningTitle,
        String weatherWarningDetails,
        WarningReport warnings,
        @JsonIgnore Map<LocalDateTime,Integer> uvByTime
) {
    public SafetyInsightDto(int uvIndex, String pollenType, int pollenRiskLevel, String title,
                            String details, WarningReport warnings) {
        this(uvIndex, pollenType, pollenRiskLevel, title, details, warnings, null);
    }

    public int uvAt(LocalDateTime time) {
        if (uvByTime == null) return uvIndex;
        return uvByTime.getOrDefault(time.withMinute(0).withSecond(0).withNano(0), -1);
    }

    public SafetyInsightDto(int uvIndex, String pollenType, int pollenRiskLevel, String title, String details) {
        this(uvIndex, pollenType, pollenRiskLevel, title, details, null);
    }

    public static SafetyInsightDto empty() {
        return new SafetyInsightDto(-1, "-", -1, "-", "-");
    }

    public boolean hasWeatherWarning() {
        return weatherWarningTitle != null
                && !weatherWarningTitle.isBlank()
                && !"-".equals(weatherWarningTitle);
    }
}
