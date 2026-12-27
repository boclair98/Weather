package com.example.WebSideProject.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.example.WebSideProject.Enum.AgeGroup;
import com.example.WebSideProject.Enum.ActivityType;
import com.example.WebSideProject.Enum.GenderType;
import com.example.WebSideProject.Enum.TemperatureSensitivity;
import lombok.Builder;
import lombok.Getter;
import lombok.extern.jackson.Jacksonized;

import java.util.ArrayList;
import java.util.List;

@Getter
@Builder(toBuilder = true)
@Jacksonized
@JsonIgnoreProperties(ignoreUnknown = true)
public class WeatherDto {
    public static final int OUTING_BASE = 100;
    public static final int OUTING_FLOOR = 20;
    private static final String INCOMPLETE_WEATHER_NOTICE = "일부 예보가 없어 날씨를 판단하기 어려워요. 외출 전 최신 예보를 확인해 주세요.";
    private static final String MISSING_TEMPERATURE_NOTICE = "기온 자료가 없어 옷차림 안내를 준비하지 못했어요. 최신 기온을 확인해 주세요.";
    private String date;
    private String time;
    private String periodLabel;
    private String sky;
    private String pty;
    private String tmp;
    private String tmn;
    private String tmx;
    /** Only present when one or both daily extremes came from an earlier KMA issue. */
    private RangeSource rangeSource;
    public record RangeSource(String fields, String issuedAt, String fetchedAt) {}
    private String pop;
    private String reh;
    private String wsd;
    private String pm10Value;
    private String pm10Grade;
    private String pm25Value;
    private String pm25Grade;
    private String airQualityStation;
    private String airQualityObservedAt;
    private String airQualityStationBasis;
    private String airQualityStationArea;
    private Integer uvIndex;
    private String pollenType;
    private Integer pollenRiskLevel;
    private String weatherWarningTitle;
    private String weatherWarningDetails;
    private WarningReport warningReport;
    private String airQualityStatus;
    private String styleHeadline;
    private String styleRecommendation;
    private TemperatureSensitivity temperatureSensitivity;
    private ActivityType activityType;
    private String dataSourceName;
    private String dataSourceUrl;
    private String forecastIssuedAt;
    private String dataFetchedAt;
    private Boolean fallbackData;
    private Integer sourceFieldCount;

    public String getDate() {
        return valueOrDash(date);
    }

    public String getTime() {
        return valueOrDash(time);
    }

    public String getPeriodLabel() {
        return valueOrDash(periodLabel);
    }

    public String getTmp() {
        return hasTemperatureData() ? tmp : "-";
    }

    public String getTmn() {
        return valueOrDash(tmn);
    }

    public String getTmx() {
        return valueOrDash(tmx);
    }

    public String getPop() {
        return hasPercentage(pop) ? pop : "-";
    }

    public String getReh() {
        return hasPercentage(reh) ? reh : "-";
    }

    public String getWsd() {
        double value = parseDouble(wsd, Double.NaN);
        return Double.isFinite(value) && value >= 0 ? wsd : "-";
    }

    public String getPm10Value() {
        return valueOrDash(pm10Value);
    }

    public String getPm25Value() {
        return valueOrDash(pm25Value);
    }

    public String getAirQualityStation() {
        return valueOrDash(airQualityStation);
    }

    public String getAirQualityStationLabel() {
        String name = getAirQualityStation();
        if ("-".equals(name)) return "측정소 미확인";
        String area = valueOrDash(airQualityStationArea);
        if ("-".equals(area)) return name + " 측정소";
        return (area.equals(name) || area.endsWith(" " + name) ? area : area + " " + name) + " 측정소";
    }

    public String getAirQualityObservedAt() {
        return valueOrDash(airQualityObservedAt);
    }

    public String getAirQualityStationBasis() {
        return airQualityStationBasis == null ? "UNAVAILABLE" : airQualityStationBasis;
    }

    public int getUvIndex() {
        return uvIndex == null ? -1 : uvIndex;
    }

    public String getPollenType() {
        return valueOrDash(pollenType);
    }

    public int getPollenRiskLevel() {
        return pollenRiskLevel == null ? -1 : pollenRiskLevel;
    }

    public String getWeatherWarningTitle() {
        return valueOrDash(weatherWarningTitle);
    }

    public String getWeatherWarningDetails() {
        return valueOrDash(weatherWarningDetails);
    }

    public String getStyleHeadline() {
        return valueOrDash(styleHeadline);
    }

    public String getStyleRecommendation() {
        return valueOrDash(styleRecommendation);
    }

    public TemperatureSensitivity getTemperatureSensitivity() {
        return temperatureSensitivity == null ? TemperatureSensitivity.NONE : temperatureSensitivity;
    }

    public ActivityType getActivityType() {
        return activityType == null ? ActivityType.DAILY : activityType;
    }

    public String getDataSourceName() {
        return dataSourceName == null || dataSourceName.isBlank() ? "기상청 단기예보" : dataSourceName;
    }

    public String getDataSourceUrl() {
        return dataSourceUrl == null || dataSourceUrl.isBlank()
                ? "https://www.weather.go.kr" : dataSourceUrl;
    }

    public String getForecastIssuedAt() {
        return valueOrDash(forecastIssuedAt);
    }

    public String getDataFetchedAt() {
        return valueOrDash(dataFetchedAt);
    }

    public boolean isFallbackData() {
        return Boolean.TRUE.equals(fallbackData);
    }

    public int getSourceFieldCount() {
        return sourceFieldCount == null ? -1 : Math.max(0, Math.min(6, sourceFieldCount));
    }

    public String getPm10Display() {
        return formatDustValue(pm10Value, pm10Grade);
    }

    public String getPm25Display() {
        return formatDustValue(pm25Value, pm25Grade);
    }

    public String getWeatherConditionLine() {
        return "강수 " + getPtyDescription() + " / 강수확률 "
                + (hasPercentage(pop) ? getPop() + "%" : "자료 없음")
                + " / 습도 " + (hasPercentage(reh) ? getReh() + "%" : "자료 없음");
    }

    /** Product comparison rules, not thresholds for an official warning. */
    public String getHoldReason() {
        if (hasWeatherWarning()) return getWeatherWarningTitle();
        if (!hasCoreWeatherData()) return "시간별 자료 부족";
        if (isFallbackData()) return "이전 예보 사용 중";
        if (coldRisk()) return "강한 추위";
        if (heatRisk()) return "심한 더위";
        if (isSnowy()) return "눈·빙판 주의";
        if (isWindRisk()) return "강한 바람";
        if (isBadAirQuality()) return "나쁜 대기질";
        if (isRainy() || getPopValue() >= 60) return "강수 주의";
        if (warningUnknown()) {
            return "기상특보 미확인";
        }
        List<WeatherRiskFactorDto> factors = getRiskFactors();
        if (scoreFrom(factors) >= 70) return "";
        return factors.stream().map(WeatherRiskFactorDto::label).distinct().limit(2)
                .collect(java.util.stream.Collectors.joining(" · "));
    }

    boolean warningUnknown() {
        return warningReport != null && List.of("UNAVAILABLE", "UNKNOWN_REGION").contains(warningReport.status());
    }

    public boolean canRecommend() {
        return getHoldReason().isEmpty();
    }

    private boolean coldRisk() {
        return hasTemperatureData() && (getTmpValue() <= -5 || getStyledTemperature() <= -5);
    }

    private boolean heatRisk() {
        return hasTemperatureData() && (getTmpValue() >= 32 || getStyledTemperature() >= 32);
    }

    public String getCondition() {
        return WeatherCondition.describe(WeatherCondition.sky(sky), WeatherCondition.precipitation(pty));
    }

    public String getEssentials() {
        List<String> items = new ArrayList<>();
        if (hasTemperatureData() && (getStyledTemperature() <= 5 || getTmpValue() <= 0)
                || getWeatherWarningTitle().contains("한파")) items.add("목도리·장갑");
        if (isSnowy()) items.add("미끄럼 방지 신발");
        if (isRainRisk() || getPopValue() >= 40) items.add(isWindRisk() ? "방수 겉옷" : "우산");
        if (isBadAirQuality()) items.add("마스크");
        if (heatRisk() || getActivityType() == ActivityType.OUTDOOR) items.add("마실 물");
        if (isUvRisk()) items.add("자외선 차단제");
        if (items.isEmpty()) return hasCoreWeatherData() ? "시간별 예보 확인" : "자료 확인 필요";
        return String.join(" · ", items);
    }

    public int getOutingScore() {
        return hasCoreWeatherData() ? scoreFrom(getRiskFactors()) : -1;
    }

    private static int scoreFrom(List<WeatherRiskFactorDto> factors) {
        int penalty = factors.stream().mapToInt(WeatherRiskFactorDto::scoreImpact).sum();
        return Math.max(OUTING_FLOOR, Math.min(OUTING_BASE, OUTING_BASE - penalty));
    }

    /**
     * Returns the exact signals used by the score in descending order of impact.
     * The list is deliberately presentation-ready so web, mail and future app clients
     * can all explain the same server-side decision without duplicating thresholds.
     */
    public List<WeatherRiskFactorDto> getRiskFactors() {
        List<WeatherRiskFactorDto> factors = new ArrayList<>();

        if (isSnowy()) {
            factors.add(risk("SNOW", "눈·빙판", "HIGH", 35 + activityBoost("PRECIPITATION"),
                    "강수형태 " + getPtyDescription(), "미끄럼 적은 신발을 신고 이동 시간을 넉넉히 잡으세요."));
        } else if (isRainy()) {
            factors.add(risk("RAIN", "비", "HIGH", 32 + activityBoost("PRECIPITATION"),
                    "강수형태 " + getPtyDescription(), isWindRisk() ? getUmbrellaAdvice() : "우산과 방수 신발을 챙기세요."));
        }

        if (getPopValue() >= 60) {
            factors.add(risk("RAIN_PROBABILITY", "높은 강수확률", "HIGH",
                    32 + activityBoost("PRECIPITATION"), "강수확률 " + getPop() + "%",
                    isWindRisk() ? getUmbrellaAdvice() : "강수에 대비해 우산을 챙기세요."));
        } else if (getPopValue() >= 40) {
            factors.add(risk("RAIN_PROBABILITY", "강수 가능성", "MEDIUM",
                    10 + activityBoost("PRECIPITATION"), "강수확률 " + getPop() + "%",
                    "외출 전 최신 강수 예보를 다시 확인하세요."));
        }

        int perceivedTemperature = hasTemperatureData() ? getStyledTemperature() : Integer.MIN_VALUE;
        if (heatRisk() || coldRisk()) {
            factors.add(risk("TEMPERATURE", heatRisk() ? "심한 더위" : "강한 추위", "HIGH",
                    45 + activityBoost("TEMPERATURE"), getTemperatureEvidence(perceivedTemperature),
                    heatRisk()
                            ? "한낮 야외 활동을 줄이고 물을 자주 마시세요."
                            : "보온 레이어와 장갑·목도리를 준비하세요."));
        } else if (hasTemperatureData() && (perceivedTemperature >= 28 || perceivedTemperature <= 5)) {
            factors.add(risk("TEMPERATURE", perceivedTemperature >= 28 ? "더운 체감" : "쌀쌀한 체감", "MEDIUM",
                    (perceivedTemperature <= 0 ? 32 : 14) + activityBoost("TEMPERATURE"), getTemperatureEvidence(perceivedTemperature),
                    perceivedTemperature >= 28
                            ? "통풍 좋은 옷과 수분을 준비하세요."
                            : "벗기 쉬운 겉옷을 한 겹 더하세요."));
        }

        if (getWsdValue() >= 8.0) {
            factors.add(risk("WIND", "강한 바람", "HIGH", 35 + activityBoost("WIND"),
                    "풍속 " + getWsd() + "m/s", "날리는 물건을 고정하고 이동 안전에 유의하세요."));
        }
        if (getRehValue() >= 85) {
            factors.add(risk("HUMIDITY", "높은 습도", "LOW", 6 + activityBoost("HUMIDITY"),
                    "습도 " + getReh() + "%", "통풍·속건 소재를 선택하세요."));
        }
        if (isBadAirQuality()) {
            factors.add(risk("AIR_QUALITY", "나쁜 대기질", "HIGH", 35 + activityBoost("AIR_QUALITY"),
                    getAirQualitySummary(), "KF80 이상 마스크를 챙기고 장시간 야외 활동을 줄이세요."));
        } else if (isModerateAirQuality()) {
            factors.add(risk("AIR_QUALITY", "보통 대기질", "LOW", 8 + activityBoost("AIR_QUALITY"),
                    getAirQualitySummary(), "민감군은 마스크를 준비하세요."));
        }
        if (isUvRisk()) {
            factors.add(risk("UV", "강한 자외선", getUvIndex() >= 11 ? "HIGH" : "MEDIUM",
                    (getUvIndex() >= 11 ? 14 : 8) + activityBoost("UV"), getUvDisplay(), getUvAdvice()));
        }
        if (isPollenRisk()) {
            factors.add(risk("POLLEN", "꽃가루", getPollenRiskLevel() >= 3 ? "HIGH" : "MEDIUM",
                    (getPollenRiskLevel() >= 3 ? 12 : 7) + activityBoost("POLLEN"),
                    getPollenDisplay(), getPollenAdvice()));
        }
        if (hasWeatherWarning()) {
            factors.add(risk("OFFICIAL_WARNING", "기상특보", "HIGH", 55,
                    getWeatherWarningTitle(), "기상청 공식 안전수칙을 우선 확인하세요."));
        }

        factors.sort((left, right) -> Integer.compare(right.scoreImpact(), left.scoreImpact()));
        return List.copyOf(factors);
    }

    public String getPersonalizationSummary() {
        return getActivityType().getLabel() + " · " + getTemperatureSensitivity().getLabel()
                + " 기준으로 체감온도와 위험 가중치를 반영했습니다.";
    }

    public String getDecisionExplanation() {
        if (!hasCoreWeatherData()) return INCOMPLETE_WEATHER_NOTICE;
        if (isFallbackData() || warningUnknown()) return getOutingScoreAdvice();
        List<WeatherRiskFactorDto> factors = getRiskFactors();
        if (factors.isEmpty()) {
            return "현재 선택 기준에서 큰 위험 신호가 없습니다. 기온 변화만 확인하고 편하게 준비하세요.";
        }
        WeatherRiskFactorDto primary = factors.get(0);
        if (factors.size() == 1) {
            return "가장 큰 변수는 " + primary.label() + "이며 " + primary.evidence() + "를 반영했습니다.";
        }
        return "가장 큰 변수는 " + primary.label() + "이며, " + factors.get(1).label()
                + "도 함께 점수에 반영했습니다.";
    }

    public Integer getPersonalizedFeelsLikeTemperature() {
        return canEstimateApparentTemperature() ? getStyledTemperature() : null;
    }

    public String getOutingScoreLabel() {
        if (!hasCoreWeatherData()) return "자료 부족";
        if (!canRecommend()) return "추천 보류";
        int score = getOutingScore();
        if (score >= 85) return "좋음";
        if (score >= 70) return "무난";
        if (score >= 50) return "주의";
        return "나쁨";
    }

    public String getOutingScoreAdvice() {
        if (!hasCoreWeatherData()) return INCOMPLETE_WEATHER_NOTICE;
        if (!canRecommend()) return getHoldReason() + " · 외출 시간 추천을 보류해요.";
        int score = getOutingScore();
        if (score >= 85) {
            return "외출하기 좋은 편이에요. 기본 준비만 해도 충분해 보여요.";
        }
        if (score >= 70) {
            return "외출은 무난하지만 날씨 변수를 한 번 챙기면 좋아요.";
        }
        if (score >= 50) {
            return "외출 전 준비물이 필요해요. 우산, 마스크, 겉옷을 확인해보세요.";
        }
        return "야외 일정은 짧게 잡는 편이 좋아요. 실내 일정도 함께 고려해보세요.";
    }

    public String getPreparationChecklist() {
        StringBuilder checklist = new StringBuilder();
        appendChecklist(checklist, "옷차림: " + getClothingAdvice());
        appendChecklist(checklist, "우산: " + getUmbrellaAdvice());
        appendChecklist(checklist, "마스크: " + getMaskAdvice());
        appendChecklist(checklist, "자외선: " + getUvAdvice());
        appendChecklist(checklist, "꽃가루: " + getPollenAdvice());
        return checklist.toString();
    }

    public String getUvGrade() {
        int value = getUvIndex();
        if (value < 0) return "정보 없음";
        if (value <= 2) return "낮음";
        if (value <= 5) return "보통";
        if (value <= 7) return "높음";
        if (value <= 10) return "매우 높음";
        return "위험";
    }

    public String getUvDisplay() {
        return getUvIndex() < 0 ? "-" : getUvIndex() + " · " + getUvGrade();
    }

    public String getUvAdvice() {
        if (getUvIndex() < 0) return "외출 전 자외선지수를 확인하세요.";
        if (getUvIndex() >= 8) return "선크림·모자 필수, 한낮 노출을 줄이세요.";
        if (getUvIndex() >= 6) return "선크림과 모자를 챙기는 편이 좋아요.";
        return "일상적인 자외선 차단이면 충분해요.";
    }

    public String getPollenGrade() {
        return switch (getPollenRiskLevel()) {
            case 0 -> "낮음";
            case 1 -> "보통";
            case 2 -> "높음";
            case 3 -> "매우 높음";
            default -> "정보 없음";
        };
    }

    public String getPollenDisplay() {
        return getPollenRiskLevel() < 0 ? "-" : getPollenType() + " · " + getPollenGrade();
    }

    public String getPollenAdvice() {
        if (getPollenRiskLevel() < 0) return "계절성 꽃가루 정보를 확인하세요.";
        if (getPollenRiskLevel() >= 2) return "알레르기 민감군은 마스크와 세안 준비를 권장해요.";
        return "꽃가루 부담은 낮은 편이에요.";
    }

    public boolean hasWeatherWarning() {
        return !"-".equals(getWeatherWarningTitle());
    }

    public String getSafetySummary() {
        List<String> insights = new ArrayList<>();
        if (hasWeatherWarning()) insights.add(getWeatherWarningTitle());
        if (getUvIndex() >= 0) insights.add("자외선 " + getUvGrade());
        if (getPollenRiskLevel() >= 0) insights.add(getPollenType() + " 꽃가루 " + getPollenGrade());
        return insights.isEmpty() ? "추가 생활안전 정보 없음" : String.join(" · ", insights);
    }

    public String getWeatherMood() {
        if (isSnowy()) {
            return "눈";
        }
        if (isRainy() || getPopValue() >= 60) {
            return "비";
        }
        if ("1".equals(sky)) {
            return "화창";
        }
        if ("4".equals(sky)) {
            return "흐림";
        }
        return "3".equals(sky) ? "구름" : "자료 없음";
    }

    public String getWeatherTheme() {
        if (isSnowy()) {
            return "snow";
        }
        if (isRainy() || getPopValue() >= 60) {
            return "rain";
        }
        if ("1".equals(sky)) {
            return "sunny";
        }
        if ("4".equals(sky)) {
            return "cloudy";
        }
        return "mild";
    }

    public String getDetailedWeatherMessage() {
        if (hasWeatherWarning() || coldRisk() || heatRisk()) return getDecisionDetail();
        if (isWindRisk() && isRainRisk()) return getUmbrellaAdvice();
        if (isSnowy()) {
            return "눈이 예상돼요. 이동 시간은 넉넉하게 잡고, 밑창이 미끄럽지 않은 신발과 따뜻한 겉옷을 준비해보세요.";
        }
        if (isRainy()) {
            return "비가 오는 날이에요. 우산은 필수에 가깝고, 밝은 색 신발보다는 방수 소재나 어두운 색 신발이 관리하기 편합니다.";
        }
        if (getPopValue() >= 60) {
            return "비가 올 가능성이 높아요. 작은 우산을 가방에 넣어두면 하루 일정이 훨씬 편해집니다.";
        }
        if (!hasCoreWeatherData()) return INCOMPLETE_WEATHER_NOTICE;
        if (!canRecommend()) return getDecisionDetail();
        if ("1".equals(sky)) {
            if (getTmpValue() >= 28) {
                return "하늘은 화창하지만 기온이 높아요. 햇빛을 피할 모자나 선크림, 통풍 좋은 옷차림을 추천해요.";
            }
            return getClothingAdvice();
        }
        if ("4".equals(sky)) {
            return "흐린 하늘이 이어질 수 있어요. 차분한 톤의 옷차림과 실내 일정이 잘 맞습니다.";
        }
        if (getTmpValue() <= 5) {
            return "날은 차가운 편이에요. 얇게 여러 겹 입고, 목 주변 보온을 챙기면 체감 추위를 줄일 수 있어요.";
        }
        return getClothingAdvice();
    }

    public String getForecastLabel() {
        String label = periodLabel == null || periodLabel.isBlank() ? "" : periodLabel.trim() + " ";
        if (date == null || !date.matches("[0-9]{8}")) return label + "예보";
        String hour = time != null && time.matches("[0-9]{4}") ? time.substring(0, 2) + "시 " : "";
        return date.substring(4, 6) + "월 " + date.substring(6, 8) + "일 " + label + hour + "예보";
    }

    public String getSkyDescription() {
        return switch (valueOrDash(sky)) {
            case "1" -> "맑음 ☀️";
            case "3" -> "구름많음 ⛅";
            case "4" -> "흐림 ☁️";
            default  -> "자료 없음";
        };
    }

    public String getPtyDescription() {
        return switch (valueOrDash(pty)) {
            case "0" -> "없음";
            case "1" -> "비 🌧️";
            case "2" -> "비/눈 🌨️";
            case "3" -> "눈 ❄️";
            case "4" -> "소나기 🌦️";
            default  -> "자료 없음";
        };
    }

    public String getSummaryMessage() {
        if (hasWeatherWarning() || coldRisk() || heatRisk()) return getDecisionDetail();
        if (isWindRisk() && isRainRisk()) return getUmbrellaAdvice();
        if (isRainy()) {
            return "비 소식이 있어요. 이동할 때 우산과 젖어도 관리하기 쉬운 신발을 꼭 챙겨주세요.";
        }
        if (isSnowy()) {
            return "눈 소식이 있어요. 길이 미끄러울 수 있으니 여유 있게 움직이면 좋아요.";
        }
        if (getPopValue() >= 60) {
            return "강수확률이 높은 편이에요. 갑작스러운 비에 대비해 작은 우산을 챙겨보세요.";
        }
        if (!hasCoreWeatherData()) return INCOMPLETE_WEATHER_NOTICE;
        if (!canRecommend()) return getDecisionDetail();
        if (getTmpValue() >= 28) {
            return "기온이 높아요. 물을 자주 마시고 한낮 야외 활동은 가볍게 조절해보세요.";
        }
        if (getTmpValue() <= 5) {
            return "쌀쌀한 날씨예요. 외출 전 겉옷과 목도리를 챙기면 든든합니다.";
        }
        if ("1".equals(sky)) {
            return "하늘이 맑은 편이에요. 가벼운 외출이나 산책하기 좋은 날씨입니다.";
        }
        if ("4".equals(sky)) {
            return "흐린 하늘이 예상돼요. 실내 일정도 함께 잡아두면 편합니다.";
        }
        return "큰 날씨 변수는 적어 보여요. 일정에 맞춰 편하게 준비해보세요.";
    }

    public String getAirQualitySummary() {
        if (!currentAirTime()) return switch (airQualityStatus) {
            case "DELAYED" -> "측정 지연 · 이전 관측";
            case "UNKNOWN_TIME" -> "측정 시각 미확인";
            case "OBSERVATION_ONLY" -> "최근 관측 · 선택일 예보 없음";
            default -> "대기질 자료 미확인";
        };
        if (!validAirGrade(pm10Grade) && !validAirGrade(pm25Grade)) {
            return "대기질 정보 -";
        }

        String prefix = "REGIONAL_REFERENCE".equals(airQualityStationBasis) ? "시·도 참고 관측 · " : "";
        return prefix + "미세먼지 " + getPm10GradeLabel() + " / 초미세먼지 " + getPm25GradeLabel();
    }

    public String getAirQualityAdvice() {
        if (isBadAirQuality()) {
            return "대기질이 좋지 않아요. 장시간 야외 활동은 줄이고 KF 마스크를 챙기는 편이 좋아요.";
        }
        if (!hasAirQuality()) {
            return "대기질 데이터가 일부 없을 때는 민감군이라면 외출 전 한 번 더 확인해보세요.";
        }
        if (isModerateAirQuality()) {
            return "대기질은 보통 수준이에요. 민감군은 장시간 외출 시 마스크를 준비해보세요.";
        }
        return "대기질이 좋은 편이에요. 환기나 가벼운 외출에 큰 부담은 적어 보여요.";
    }

    public String getMaskAdvice() {
        if (isBadAirQuality()) {
            return "KF80 이상 마스크 추천";
        }
        if (isModerateAirQuality()) {
            return "민감군은 마스크 권장";
        }
        if (!hasAirQuality()) {
            return "외출 전 대기질 재확인";
        }
        return "필수는 아니에요";
    }

    public String getClothingAdvice() {
        if (!hasTemperatureData()) return MISSING_TEMPERATURE_NOTICE;
        int temperature = getStyledTemperature();
        if (temperature >= 28) {
            return "반팔, 얇은 셔츠, 통풍이 좋은 옷";
        }
        if (temperature >= 20) {
            return "얇은 긴팔, 셔츠, 가벼운 겉옷";
        }
        if (temperature >= 12) {
            return "가디건, 자켓, 얇은 니트";
        }
        if (temperature >= 6) {
            return "코트, 니트, 따뜻한 겉옷";
        }
        return "패딩, 목도리, 장갑처럼 보온력 있는 옷";
    }

    public String getUmbrellaAdvice() {
        if (isWindRisk() && (isRainRisk() || getPopValue() >= 30)) return "강풍에 대비해 방수 겉옷을 준비하세요";
        if (isRainRisk()) {
            return "챙기는 것을 추천해요";
        }
        if (getPopValue() >= 30) {
            return "작은 우산이 있으면 안심돼요";
        }
        if (!hasPrecipitationData()) return "강수 자료가 부족해요. 외출 전 비 예보를 다시 확인해 주세요";
        return "필수는 아니에요";
    }

    public String getStyleRecommendation(AgeGroup ageGroup, GenderType gender) {
        return getStyleRecommendation(ageGroup, gender, TemperatureSensitivity.NONE, ActivityType.DAILY);
    }

    public String getStyleRecommendation(
            AgeGroup ageGroup,
            GenderType gender,
            TemperatureSensitivity sensitivity,
            ActivityType activity
    ) {
        if (!hasTemperatureData()) return MISSING_TEMPERATURE_NOTICE;
        AgeGroup selectedAgeGroup = ageGroup == null ? AgeGroup.NONE : ageGroup;
        GenderType selectedGender = gender == null ? GenderType.NONE : gender;
        WeatherDto personalized = toBuilder()
                .temperatureSensitivity(sensitivity == null ? TemperatureSensitivity.NONE : sensitivity)
                .activityType(activity == null ? ActivityType.DAILY : activity)
                .build();
        return personalized.getStyleHeadline(selectedAgeGroup, selectedGender, sensitivity, activity) + " "
                + personalized.getLayeringAdvice() + " "
                + personalized.getMaterialAdvice() + " "
                + personalized.getStyleCaution();
    }

    public WeatherDto withStylePreference(AgeGroup ageGroup, GenderType gender) {
        return withStylePreference(ageGroup, gender, TemperatureSensitivity.NONE, ActivityType.DAILY);
    }

    public WeatherDto withStylePreference(
            AgeGroup ageGroup,
            GenderType gender,
            TemperatureSensitivity sensitivity,
            ActivityType activity
    ) {
        AgeGroup selectedAgeGroup = ageGroup == null ? AgeGroup.NONE : ageGroup;
        GenderType selectedGender = gender == null ? GenderType.NONE : gender;
        TemperatureSensitivity selectedSensitivity = sensitivity == null
                ? TemperatureSensitivity.NONE : sensitivity;
        ActivityType selectedActivity = activity == null ? ActivityType.DAILY : activity;
        WeatherDto personalized = toBuilder()
                .temperatureSensitivity(selectedSensitivity)
                .activityType(selectedActivity)
                .build();
        return personalized.toBuilder()
                .styleHeadline(personalized.getStyleHeadline(
                        selectedAgeGroup, selectedGender, selectedSensitivity, selectedActivity))
                .styleRecommendation(personalized.getStyleRecommendation(
                        selectedAgeGroup, selectedGender, selectedSensitivity, selectedActivity))
                .build();
    }

    public String getStyleHeadline(AgeGroup ageGroup, GenderType gender) {
        return getStyleHeadline(ageGroup, gender, TemperatureSensitivity.NONE, ActivityType.DAILY);
    }

    public String getStyleHeadline(
            AgeGroup ageGroup,
            GenderType gender,
            TemperatureSensitivity sensitivity,
            ActivityType activity
    ) {
        if (!hasTemperatureData()) return "기온 자료 확인이 필요해요";
        TemperatureSensitivity selectedSensitivity = sensitivity == null
                ? TemperatureSensitivity.NONE : sensitivity;
        ActivityType selectedActivity = activity == null ? ActivityType.DAILY : activity;
        String context = getStyleContext(selectedSensitivity, selectedActivity);

        if (isSnowy()) {
            return context + " 미끄럼과 보온을 함께 잡는 룩이 좋아요.";
        }
        if (isRainy() || getPopValue() >= 60) {
            return context + " 비에 강하고 빨리 마르는 룩이 좋아요.";
        }
        if (isBadAirQuality()) {
            return context + " 세탁 쉬운 소재와 마스크 조합이 좋아요.";
        }
        if (getStyledTemperature() >= 30) {
            return context + " 통풍이 핵심인 가벼운 룩이 좋아요.";
        }
        if (getStyledTemperature() <= 5) {
            return context + " 레이어드와 보온 액세서리가 핵심이에요.";
        }
        if ("1".equals(sky)) {
            return context + " 밝은 포인트를 주기 좋은 날이에요.";
        }
        return context + " 단정하고 조절하기 쉬운 레이어드가 좋아요.";
    }

    public String getTopAdvice() {
        if (!hasTemperatureData()) return MISSING_TEMPERATURE_NOTICE;
        int temperature = getStyledTemperature();
        if (getActivityType() == ActivityType.FORMAL && temperature >= 18) {
            return "통기성 좋은 셔츠나 블라우스, 가벼운 재킷";
        }
        if (getActivityType() == ActivityType.OUTDOOR && temperature >= 18) {
            return "흡습·속건 티셔츠와 움직임 편한 얇은 레이어";
        }
        if (temperature >= 30) {
            return "얇은 반팔, 린넨 셔츠, 통풍 좋은 니트";
        }
        if (temperature >= 24) {
            return "반팔 위 가벼운 셔츠, 얇은 카디건";
        }
        if (temperature >= 18) {
            return "긴팔 티셔츠, 셔츠, 얇은 니트";
        }
        if (temperature >= 10) {
            return "니트, 스웨트셔츠, 셔츠 위 자켓";
        }
        if (temperature >= 4) {
            return "두께감 있는 니트, 기모 이너, 보온 셔츠";
        }
        return "히트텍 계열 이너, 두꺼운 니트, 보온 베이스";
    }

    public String getBottomAdvice() {
        if (!hasTemperatureData()) return MISSING_TEMPERATURE_NOTICE;
        int temperature = getStyledTemperature();
        if (isRainy() || isSnowy()) {
            return "물 튐이 덜 보이는 어두운 팬츠나 발목이 편한 하의";
        }
        if (temperature >= 28) {
            return "와이드 팬츠, 쇼츠, 얇은 코튼 팬츠";
        }
        if (temperature <= 5) {
            return "기모 팬츠, 두께감 있는 데님, 울 혼방 팬츠";
        }
        if (getActivityType() == ActivityType.OUTDOOR) {
            return "신축성 좋은 조거·트레킹 팬츠처럼 움직이기 편한 하의";
        }
        if (getActivityType() == ActivityType.FORMAL) {
            return "구김 적은 슬랙스나 단정한 미디 길이 하의";
        }
        return "데님, 슬랙스, 치노 팬츠처럼 활동성 있는 하의";
    }

    public String getOuterAdvice() {
        if (getWeatherWarningTitle().contains("한파") || coldRisk()) return "두꺼운 패딩 또는 방한 코트";
        if (!hasTemperatureData()) return MISSING_TEMPERATURE_NOTICE;
        int temperature = getStyledTemperature();
        if (temperature >= 26) {
            return "실내 냉방을 대비한 얇은 셔츠";
        }
        if (temperature >= 18) {
            return "가벼운 재킷 또는 카디건";
        }
        if (temperature >= 10) {
            return "바람을 막는 재킷이나 트렌치코트";
        }
        if (temperature >= 4) {
            return "울 코트나 얇은 패딩";
        }
        return "패딩 또는 두꺼운 코트";
    }

    public String getFootwearAdvice() {
        if (isSnowy()) {
            return "미끄럼 방지 방수화";
        }
        if (isRainy() || getPopValue() >= 60) {
            return "방수 운동화 또는 장화";
        }
        if (getWsdValue() >= 8.0) {
            return "발을 잘 잡아 주는 운동화";
        }
        if (!hasCoreWeatherData()) return "날씨 자료가 부족해요. 이동 전 강수와 기온을 확인해 주세요";
        if (coldRisk() || getWeatherWarningTitle().contains("한파")) return "미끄럼 방지 방한화";
        if (getActivityType() == ActivityType.COMMUTE) return "걷기 편한 출퇴근용 운동화";
        if (getActivityType() == ActivityType.OUTDOOR) {
            return "쿠션과 접지력이 좋은 워킹화 또는 트레킹화";
        }
        if (getActivityType() == ActivityType.FORMAL) {
            return "오래 걸어도 편한 로퍼나 낮은 굽의 단정한 신발";
        }
        if (getStyledTemperature() >= 28) {
            return "통풍 좋은 스니커즈나 샌들";
        }
        return "걷기 편한 운동화";
    }

    public String getColorPalette() {
        if (!hasTemperatureData()) return "기온 확인 필요";
        if (isSnowy()) {
            return "차콜, 아이보리, 딥그린";
        }
        if (isRainy() || getPopValue() >= 60) {
            return "네이비, 그레이, 블랙";
        }
        if (isBadAirQuality()) {
            return "라이트그레이, 카키, 워시드블루";
        }
        if (getStyledTemperature() >= 28) {
            return "화이트, 스카이블루, 라이트베이지";
        }
        if (getStyledTemperature() <= 5) {
            return "카멜, 버건디, 다크브라운";
        }
        if ("1".equals(sky)) {
            return "크림, 민트, 데님블루";
        }
        return "오트밀, 네이비, 세이지";
    }

    public String getMaterialAdvice() {
        if (!hasTemperatureData()) return MISSING_TEMPERATURE_NOTICE;
        if (isSnowy()) {
            return "겉감은 물기를 털기 쉬운 소재, 안쪽은 플리스나 울처럼 열을 잡는 소재가 안정적이에요.";
        }
        if (isRainy() || getPopValue() >= 60) {
            return "나일론, 코팅 코튼, 폴리 혼방처럼 젖어도 빨리 마르는 소재를 추천해요.";
        }
        int temperature = getStyledTemperature();
        if (temperature <= 5) {
            return "울, 플리스, 기모 소재처럼 공기층을 만드는 소재가 체감 온도를 올려줘요.";
        }
        if (temperature >= 28 || (temperature >= 24 && getRehValue() >= 80)) {
            return "린넨, 얇은 코튼, 기능성 드라이 소재처럼 몸에 달라붙지 않는 소재가 좋아요.";
        }
        return "코튼, 니트, 가벼운 울 혼방처럼 구김이 적고 움직이기 편한 소재가 좋아요.";
    }

    public String getLayeringAdvice() {
        if (!hasTemperatureData()) return MISSING_TEMPERATURE_NOTICE;
        int temperature = getStyledTemperature();
        if (temperature >= 28) {
            return "상의는 짧고 가볍게, 실내 냉방용 얇은 겉옷만 더하세요.";
        }
        if (temperature >= 18) {
            return "얇은 상의와 벗기 쉬운 겉옷 조합이 온도 변화에 강해요.";
        }
        if (temperature >= 8) {
            return "이너, 니트, 자켓 3단 구성이 아침저녁 체감에 안정적이에요.";
        }
        return "보온 이너와 두꺼운 아우터를 분리해 실내외 온도 차에 대응하세요.";
    }

    public String getStyleCaution() {
        if (coldRisk()) return "보온 내의와 목도리, 장갑을 챙기세요.";
        if (isSnowy()) {
            return "긴 밑단이나 매끄러운 밑창은 피하는 편이 안전합니다.";
        }
        if (isRainy() || getPopValue() >= 60) {
            return "밝은 스웨이드, 긴 와이드 팬츠처럼 물 얼룩이 남기 쉬운 아이템은 피해주세요.";
        }
        if (isBadAirQuality()) {
            return "먼지가 붙기 쉬운 퍼 소재보다 세탁 쉬운 겉옷이 좋습니다.";
        }
        if (getWsdValue() >= 8.0) {
            return "가벼운 모자나 날리는 스카프는 고정감 있게 매치하세요.";
        }
        if (!hasCoreWeatherData()) return INCOMPLETE_WEATHER_NOTICE;
        if (getActivityType() == ActivityType.OUTDOOR) {
            return "장시간 활동이면 여벌 양말과 가벼운 수분 보충 용품도 챙겨주세요.";
        }
        if (getActivityType() == ActivityType.FORMAL) {
            return "실내 냉난방을 고려해 벗어도 단정한 레이어를 구성하세요.";
        }
        if (getStyledTemperature() >= 30) {
            return "두꺼운 데님이나 어두운 긴팔은 한낮 체감 온도를 크게 올릴 수 있어요.";
        }
        return "큰 변수는 적지만 오래 걷는 일정이면 신발 착화감을 우선하세요.";
    }

    public String getMailHeroColor() {
        if (isSnowy()) {
            return "#2f6f9f";
        }
        if (isRainy() || getPopValue() >= 60) {
            return "#1f4f7a";
        }
        if ("1".equals(sky)) {
            return "#b45309";
        }
        if ("4".equals(sky)) {
            return "#475569";
        }
        return "#0f766e";
    }

    public String getOutdoorAdvice() {
        double windSpeed = getWsdValue();
        int humidity = getRehValue();

        if (hasWeatherWarning()) {
            return getWeatherWarningTitle() + " · 기상청 안내를 확인하세요.";
        }
        if (isUvRisk()) {
            return "자외선이 강해 그늘 중심으로 움직이고 한낮 노출을 줄여주세요.";
        }
        if (isPollenRisk()) {
            return "꽃가루 위험이 높아 민감군은 야외 활동 시간을 줄이는 편이 좋아요.";
        }
        if (isBadAirQuality()) {
            return "미세먼지가 높아 야외 활동은 짧게 조절하는 편이 좋아요.";
        }
        if (isRainy() || isSnowy()) {
            return "야외 일정은 이동 동선을 짧게 잡아보세요.";
        }
        if (!hasCoreWeatherData()) return INCOMPLETE_WEATHER_NOTICE;
        if (!canRecommend()) return getOutingScoreAdvice();
        if (windSpeed >= 8.0) {
            return "바람이 강한 편이라 가벼운 물건은 잘 고정해주세요.";
        }
        if (getTmpValue() >= 30) {
            return "한낮 장시간 야외 활동은 피하는 편이 좋아요.";
        }
        if (humidity >= 80) {
            return "습도가 높아 체감이 답답할 수 있어요.";
        }
        return "야외 활동에 큰 무리는 없어 보여요.";
    }

    public boolean isRainRisk() {
        return isRainy() || isSnowy() || getPopValue() >= 60;
    }

    public boolean isTemperatureRisk() {
        return hasTemperatureData() && (getTmpValue() >= 30 || getTmpValue() <= 5);
    }

    public boolean isAirQualityRisk() {
        return isBadAirQuality();
    }

    public boolean isWindRisk() {
        return getWsdValue() >= 8.0;
    }

    public boolean isUvRisk() {
        return getUvIndex() >= 8;
    }

    public boolean isPollenRisk() {
        return getPollenRiskLevel() >= 2;
    }

    public boolean isOfficialWarningRisk() {
        return hasWeatherWarning();
    }

    public String getSmartAlertSummary() {
        List<String> alerts = new ArrayList<>();
        if (isRainRisk()) alerts.add(isSnowy() ? "눈·빙판" : isWindRisk() ? "강수·방수 겉옷" : "비·우산");
        if (isTemperatureRisk()) alerts.add(getTmpValue() >= 30 ? "더위" : "추위");
        if (isAirQualityRisk()) alerts.add("대기질");
        if (isWindRisk()) alerts.add("강풍");
        if (isUvRisk()) alerts.add("자외선");
        if (isPollenRisk()) alerts.add("꽃가루");
        if (isOfficialWarningRisk()) alerts.add(getWeatherWarningTitle());
        if (!alerts.isEmpty()) return String.join(" · ", alerts) + " 주의";
        if (!canRecommend()) return getHoldReason() + " · 추천 보류";
        return "확인된 예보에서 알림 조건에 해당하는 항목 없음";
    }

    /**
     * A short, action-first decision title shared by the web card and email.
     * Keeping this on the server makes the most important sentence consistent
     * for every client and avoids duplicating weather thresholds in JavaScript.
     */
    public String getDecisionHeadline() {
        if (hasWeatherWarning()) {
            return "기상특보를 먼저 확인하세요";
        }
        if (isSnowy()) {
            return "미끄럼을 피할 준비가 필요해요";
        }
        if (isRainRisk()) {
            return isWindRisk() ? getUmbrellaAdvice() : "강수에 대비해 우산을 챙기세요";
        }
        if (isBadAirQuality()) {
            return "공기가 탁해 야외 시간을 줄여요";
        }
        if (!hasCoreWeatherData()) return "일부 날씨 정보를 확인하고 있어요";
        if (!canRecommend()) return getHoldReason() + " · 시간 추천 보류";
        if (getOutingScore() >= 85) {
            return "예보상 외출 부담이 적은 시간이에요";
        }
        if (getOutingScore() >= 70) {
            return "가볍게 준비하면 무난한 날이에요";
        }
        return "외출 전 작은 준비가 필요한 날이에요";
    }

    /** A one-sentence reason that can be read without opening a detail panel. */
    public String getDecisionDetail() {
        if (hasWeatherWarning()) {
            return getWeatherWarningTitle() + " · 해당 지역과 발효 시각을 확인하세요.";
        }
        if (coldRisk()) return "기온 또는 체감이 낮아요. 두꺼운 패딩과 목도리, 장갑을 챙기세요.";
        if (heatRisk()) return "기온 또는 체감이 높아요. 물을 챙기고 야외 활동을 줄이세요.";
        if (isRainRisk()) {
            return getUmbrellaAdvice() + " · " + getOutingScoreAdvice();
        }
        if (isBadAirQuality()) {
            return getAirQualityAdvice();
        }
        if (!hasCoreWeatherData()) return INCOMPLETE_WEATHER_NOTICE;
        return getOutingScoreAdvice();
    }

    /**
     * Describes data completeness rather than pretending a forecast has a
     * statistical probability. This keeps the UI transparent when a fallback
     * response or a partially populated KMA payload is used.
     */
    public String getDataQualityLabel() {
        if (isFallbackData()) {
            return "마지막 정상자료";
        }
        int fields = getSourceFieldCount();
        if (fields < 0 && !hasCoreWeatherData()) return "자료 확인 필요";
        if (fields < 0 || fields >= 6) {
            return "원천자료 확인";
        }
        if (fields >= 4) {
            return "일부 항목 보완";
        }
        return "자료 확인 필요";
    }

    private String getStyleContext(TemperatureSensitivity sensitivity, ActivityType activity) {
        String sensitivityLabel = switch (sensitivity) {
            case COLD -> "추위를 많이 타는 체감 기준으로";
            case HEAT -> "더위를 많이 타는 체감 기준으로";
            default -> "보통 체감 기준으로";
        };
        return activity.getLabel() + " 일정에는 " + sensitivityLabel;
    }

    private WeatherRiskFactorDto risk(
            String code,
            String label,
            String severity,
            int scoreImpact,
            String evidence,
            String action
    ) {
        return new WeatherRiskFactorDto(code, label, severity, scoreImpact, evidence, action);
    }

    private int activityBoost(String category) {
        return switch (getActivityType()) {
            case OUTDOOR -> switch (category) {
                case "PRECIPITATION", "UV" -> 5;
                case "TEMPERATURE", "WIND", "AIR_QUALITY", "POLLEN" -> 4;
                default -> 0;
            };
            case COMMUTE -> switch (category) {
                case "PRECIPITATION" -> 4;
                case "WIND" -> 2;
                default -> 0;
            };
            case FORMAL -> switch (category) {
                case "PRECIPITATION" -> 3;
                case "HUMIDITY" -> 2;
                default -> 0;
            };
            default -> 0;
        };
    }

    private String getTemperatureEvidence(int perceivedTemperature) {
        if (!canEstimateApparentTemperature()) return "기온 " + getTmp() + "°C · 체감 자료 부족";
        if (getTemperatureSensitivity() == TemperatureSensitivity.NONE) {
            return "기온 " + getTmp() + "°C · 추정 체감 " + perceivedTemperature + "°C";
        }
        return "기온 " + getTmp() + "°C · 개인 체감 " + perceivedTemperature + "°C";
    }

    private boolean hasAirQuality() {
        return airRelevant() && validAirGrade(pm10Grade) && validAirGrade(pm25Grade);
    }

    private boolean validAirGrade(String grade) {
        return grade != null && grade.matches("[1-4]");
    }

    private boolean isBadAirQuality() {
        return airRelevant() && (getAirGradeValue(pm10Grade) >= 3 || getAirGradeValue(pm25Grade) >= 3);
    }

    private boolean isModerateAirQuality() {
        return airRelevant() && (getAirGradeValue(pm10Grade) == 2 || getAirGradeValue(pm25Grade) == 2);
    }

    private boolean airRelevant() {
        return !"REGIONAL_REFERENCE".equals(airQualityStationBasis) && currentAirTime();
    }

    private boolean currentAirTime() {
        return airQualityStatus == null || "CURRENT".equals(airQualityStatus) || "PARTIAL".equals(airQualityStatus);
    }

    private String getPm10GradeLabel() {
        return getAirGradeLabel(pm10Grade);
    }

    private String getPm25GradeLabel() {
        return getAirGradeLabel(pm25Grade);
    }

    private String getAirGradeLabel(String grade) {
        return switch (valueOrDash(grade)) {
            case "1" -> "좋음";
            case "2" -> "보통";
            case "3" -> "나쁨";
            case "4" -> "매우 나쁨";
            default -> "정보 없음";
        };
    }

    private int getAirGradeValue(String grade) {
        return parseInt(grade, 0);
    }

    private boolean isRainy() {
        return "1".equals(pty) || "2".equals(pty) || "4".equals(pty);
    }

    private boolean isSnowy() {
        return "2".equals(pty) || "3".equals(pty);
    }

    public boolean hasTemperatureData() {
        try {
            int value = Integer.parseInt(tmp);
            return value >= -100 && value <= 100;
        } catch (Exception ignored) {
            return false;
        }
    }

    public boolean hasPrecipitationData() {
        return hasPercentage(pop) && List.of("0", "1", "2", "3", "4").contains(valueOrDash(pty));
    }

    private boolean canEstimateApparentTemperature() {
        double wind = parseDouble(wsd, Double.NaN);
        return hasTemperatureData() && hasPercentage(reh) && Double.isFinite(wind) && wind >= 0;
    }

    public boolean hasCoreWeatherData() {
        return canEstimateApparentTemperature() && hasPrecipitationData()
                && List.of("1", "3", "4").contains(valueOrDash(sky));
    }

    private boolean hasPercentage(String value) {
        int parsed = parseInt(value, -1);
        return parsed >= 0 && parsed <= 100;
    }

    private int getTmpValue() {
        return Integer.parseInt(tmp);
    }

    private int getStyledTemperature() {
        if (!hasTemperatureData()) throw new IllegalStateException("기온 자료 없음");
        int estimate = canEstimateApparentTemperature()
                ? CurrentWeatherDto.calculateApparentTemperature(getTmpValue(), getRehValue(), getWsdValue())
                : getTmpValue();
        return switch (getTemperatureSensitivity()) {
            case COLD -> estimate - 3;
            case HEAT -> estimate + 2;
            default -> estimate;
        };
    }

    private int getPopValue() {
        return hasPercentage(pop) ? parseInt(pop, 0) : 0;
    }

    private int getRehValue() {
        return hasPercentage(reh) ? parseInt(reh, 0) : 0;
    }

    private double getWsdValue() {
        double value = parseDouble(wsd, Double.NaN);
        return Double.isFinite(value) && value >= 0 ? value : 0.0;
    }

    private int parseInt(String value, int defaultValue) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private double parseDouble(String value, double defaultValue) {
        try {
            return Double.parseDouble(value);
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private String formatDustValue(String value, String grade) {
        String dustValue = valueOrDash(value);
        String gradeLabel = getAirGradeLabel(grade);
        if ("-".equals(dustValue)) {
            return "-";
        }
        if (!currentAirTime() || "정보 없음".equals(gradeLabel)) {
            return dustValue + "㎍/㎥";
        }
        return dustValue + "㎍/㎥ · " + gradeLabel;
    }

    private String valueOrDash(String value) {
        if (value == null || value.isBlank() || "null".equalsIgnoreCase(value)) {
            return "-";
        }
        return value;
    }

    private void appendChecklist(StringBuilder checklist, String item) {
        if (!checklist.isEmpty()) {
            checklist.append(" / ");
        }
        checklist.append(item);
    }
}
