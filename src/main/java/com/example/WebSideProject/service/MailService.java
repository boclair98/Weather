package com.example.WebSideProject.service;

import com.example.WebSideProject.Enum.WeatherPeriod;
import com.example.WebSideProject.dto.WeatherDto;
import com.example.WebSideProject.dto.HourlyWeatherDto;
import com.example.WebSideProject.dto.WeatherMailBriefingDto;
import com.example.WebSideProject.entity.User;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
@RequiredArgsConstructor
public class MailService {

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;
    private final WeatherMailHistoryService weatherMailHistoryService;
    private final WeatherService weatherService;
    private final MailDispatchGate dispatchGate;

    @Value("${app.base-url:http://localhost:8080}")
    private String appBaseUrl;

    private Clock clock = Clock.systemUTC();

    @Async
    public void sendWeatherMail(User user, WeatherService.MailEdition edition) {
        sendWeatherMailInternal(user, edition, null, MailDispatchGate.Slot.welcome());
    }

    /** For the administrator's single test recipient only. Creates no subscription. */
    @Async
    public void sendAdminPreview(User recipient, WeatherDto weather) {
        if (recipient.getId() != null) throw new IllegalArgumentException("테스트 전용 수신자가 필요합니다.");
        HourlyWeatherDto hourly = null;
        try {
            int dayOffset = WeatherMailBriefingDto.hourlyDayOffset(weather, clock);
            if (dayOffset >= 0) {
                hourly = weatherService.getHourlyWeather(recipient.getNx(), recipient.getNy(), recipient.getLocationName(), dayOffset);
            }
        } catch (RuntimeException unavailable) {
            log.warn("관리자 미리보기에서 시간별 자료를 확인할 수 없습니다.");
        }
        sendWeatherMailInternal(recipient, new WeatherService.MailEdition(weather, hourly), "[날씨한편] 테스트 메일", null);
    }

    @Async
    public void sendSmartAlertMail(User user, WeatherService.MailEdition edition, String alertSummary, String fingerprint) {
        sendWeatherMailInternal(user, edition, "[날씨 주의] " + alertSummary, MailDispatchGate.Slot.alert(fingerprint));
    }

    @Async
    public CompletableFuture<Void> sendScheduledMail(User user, WeatherPeriod period, LocalDateTime due) {
        var slot = new MailDispatchGate.Slot(period, due, null);
        if (due != null && MailDispatchGate.expiredAt(due, LocalDateTime.now(clock.withZone(ZoneId.of("Asia/Seoul"))))) {
            dispatchGate.closeExpired(user, slot);
            return CompletableFuture.completedFuture(null);
        }
        WeatherService.MailEdition edition;
        try {
            edition = weatherService.getDeliveryWeather(user, period);
        } catch (RuntimeException failure) {
            preparationFailed(user, null, slot, failure);
            return CompletableFuture.completedFuture(null);
        }
        sendWeatherMailInternal(user, edition, null, slot);
        return CompletableFuture.completedFuture(null);
    }

    @Async
    public void sendEmailVerificationMail(Long id, String email, String verificationCode) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setTo(email);
            helper.setSubject("날씨한편 이메일 인증");

            Context context = new Context();
            context.setVariable("email", email);
            context.setVariable("verificationCode", verificationCode);
            String html = templateEngine.process("email-verification-mail", context);
            helper.setText(html, true);
            if (!dispatchGate.verificationPending(id, email)) return;
            mailSender.send(message);
            log.info("이메일 인증 메일 발송 완료");
        } catch (Exception e) {
            log.error("인증 메일 처리 실패 ({})", e.getClass().getSimpleName());
        }
    }

    private void sendWeatherMailInternal(User user, WeatherService.MailEdition edition, String subject, MailDispatchGate.Slot slot) {
        WeatherDto weather = edition.forecast();
        MimeMessage message;
        try {
            if (slot != null && (user.getUnsubscribeToken() == null || user.getUnsubscribeToken().isBlank())) {
                User repaired = dispatchGate.repairUnsubscribeLink(user);
                if (repaired == null) return;
                user = repaired;
            }
            WeatherDto styledWeather = weather.withStylePreference(
                    user.getAgeGroup(),
                    user.getGender(),
                    user.getTemperatureSensitivity(),
                    user.getActivityType()
            );

            message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setTo(user.getEmail());
            WeatherMailBriefingDto briefing = WeatherMailBriefingDto.from(styledWeather, edition.hourly(), clock);
            helper.setSubject(subject == null
                    ? "[날씨한편] " + valueOrDash(user.getLocationName()) + " · " + briefing.dateLabel()
                    : subject + " · " + valueOrDash(user.getLocationName()));

            Context context = new Context();
            context.setVariable("name", valueOrDash(user.getName()));
            context.setVariable("email", user.getEmail());
            context.setVariable("locationName", valueOrDash(user.getLocationName()));
            context.setVariable("weather", styledWeather);
            context.setVariable("briefing", briefing);
            String dashboardUrl = forecastUrl(user, styledWeather);
            String manageUrl = appBaseUrl + "#manage-subscription";
            String warning = slot != null && slot.fingerprint() != null ? subject : null;
            context.setVariable("dashboardUrl", dashboardUrl);
            context.setVariable("manageUrl", manageUrl);
            context.setVariable("alertSummary", warning);
            String unsubscribeUrl = slot == null ? null : appBaseUrl + "/api/users/unsubscribe?token=" + encode(user.getUnsubscribeToken());
            context.setVariable("unsubscribeUrl", unsubscribeUrl);

            String html = templateEngine.process("weather-mail", context);
            helper.setText((warning == null ? "" : warning + "\n\n")
                    + briefing.plainText(valueOrDash(user.getLocationName()), dashboardUrl, unsubscribeUrl)
                    + (slot == null ? "" : "\n알림 설정 관리 " + manageUrl)
                    + "\n자료 제공: " + styledWeather.getDataSourceName() + " · " + styledWeather.getDataSourceUrl(), html);

        } catch (MessagingException | RuntimeException failure) {
            preparationFailed(user, weather, slot, failure);
            return;
        }

        if (slot != null && !dispatchGate.claim(user, slot)) return;
        // An exception during transport may follow acceptance by the remote
        // server. Never retry the slot solely because the reply was lost.
        try {
            mailSender.send(message);
        } catch (RuntimeException failure) {
            log.warn("SMTP 전송을 확인하지 못했습니다 ({})", failure.getClass().getSimpleName());
            if (slot != null) {
                if (failure instanceof org.springframework.mail.MailAuthenticationException
                        || failure instanceof org.springframework.mail.MailParseException) {
                    weatherMailHistoryService.recordFailure(user, weather, failure);
                } else {
                    weatherMailHistoryService.recordUnknown(user, weather, failure);
                }
            }
            return;
        }
        if (slot == null) return;
        try {
            weatherMailHistoryService.recordSuccess(user, weather);
        } catch (RuntimeException historyFailure) {
            log.error("메일 서버 인수 후 이력 기록 실패 ({})", historyFailure.getClass().getSimpleName());
        }
    }

    private void preparationFailed(User user, WeatherDto weather, MailDispatchGate.Slot slot, Exception failure) {
        log.warn("메일 발송 준비 실패 ({})", failure.getClass().getSimpleName());
        if (slot == null) return;
        if (slot.scheduledAt() != null) {
            LocalDateTime now = LocalDateTime.now(clock.withZone(ZoneId.of("Asia/Seoul")));
            if (now.isBefore(slot.scheduledAt().plusMinutes(MailDispatchGate.RECOVERY_MINUTES))) return;
            // Close the failed slot only on the last recovery tick.
            if (!dispatchGate.claim(user, slot)) return;
        }
        if (weather == null) weatherMailHistoryService.recordPreparationFailure(user, slot.period(), failure);
        else weatherMailHistoryService.recordFailure(user, weather, failure);
    }

    // The fragment is consumed locally. Never include street addresses, POIs,
    // recipient identifiers, exact coordinates or the unsubscribe credential.
    String forecastUrl(User user, WeatherDto point) {
        WeatherArea area = WeatherArea.from(user.getLocationName());
        String label = area.province();
        if (!label.isBlank() && area.district().matches("[가-힣]{1,10}[시군구]")) label = area.label();
        if (label.isBlank()) label = "메일 수신 지역";
        String date = valueOrDash(point.getDate()).replace("-", "");
        String time = valueOrDash(point.getTime()).replace(":", "");
        return appBaseUrl + "#forecast?location=" + encode(label) + "&nx=" + user.getNx() + "&ny=" + user.getNy()
                + (date.matches("[0-9]{8}") ? "&date=" + date : "")
                + (time.matches("([01][0-9]|2[0-3])00") ? "&hour=" + time.substring(0, 2) : "");
    }

    private String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String valueOrDash(String value) {
        if (value == null || value.isBlank() || "null".equalsIgnoreCase(value)) {
            return "-";
        }
        return value;
    }
}
