package com.example.WebSideProject.scheduler;

import com.example.WebSideProject.Enum.WeatherPeriod;
import com.example.WebSideProject.dto.WeatherDto;
import com.example.WebSideProject.entity.User;
import com.example.WebSideProject.service.MailService;
import com.example.WebSideProject.service.UserService;
import com.example.WebSideProject.service.WeatherService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;

@Slf4j
@Component
@RequiredArgsConstructor
public class SmartWeatherAlertScheduler {
    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");

    private final WeatherService weatherService;
    private final UserService userService;
    private final MailService mailService;
    private Clock clock = Clock.systemUTC();

    @Scheduled(cron = "0 15 7-21/2 * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "smart-weather-alert", lockAtLeastFor = "PT1M", lockAtMostFor = "PT25M")
    public void sendSmartWeatherAlerts() {
        WeatherPeriod period = currentPeriod();
        long cursor = 0;
        while (true) {
            List<User> users = userService.activePage(cursor, true);
            if (users.isEmpty()) return;
            for (User user : users) {
                cursor = user.getId();
                prepare(user, period);
            }
        }
    }

    private void prepare(User user, WeatherPeriod period) {
        try {
            if (!user.isSmartAlertEnabled() || !user.isSubscribed() || user.isPaused()) return;
            var window = weatherService.getAlertWindow(user, period);
            // Send one message per check. Preserve the first matching hour for each category.
            var alerts = new LinkedHashMap<String, String>();
            if (window.warnings() != null && !window.warnings().isBlank() && !"-".equals(window.warnings())) {
                alerts.put(window.warnings(), window.warnings());
            }
            WeatherDto selected = null;
            for (WeatherDto point : window.points()) {
                for (String alert : enabledAlerts(user, point)) {
                    if (selected == null) selected = point;
                    String time = point.getTime();
                    boolean timed = time != null && time.matches("[0-9]{4}") && !alert.equals("대기질") && !alert.equals("꽃가루");
                    alerts.putIfAbsent(alert, timed ? time.substring(0, 2) + "시 " + alert : alert);
                }
            }
            if (alerts.isEmpty()) return;
            if (selected == null) selected = window.points().get(0);
            // The subject covers the check window. The selected forecast retains only the
            // warnings that overlap its own hour, and the full bulletin lists any end times.
            String label = String.join(" · ", alerts.values());
            String fingerprint = selected.getDate() + ":" + period.name() + ":" + String.join("-", alerts.keySet());
            if (fingerprint.length() > 160) fingerprint = fingerprint.substring(0, 160);
            if (!user.hasReceivedSmartAlert(fingerprint)) {
                mailService.sendSmartAlertMail(user, new WeatherService.MailEdition(selected, window.hourly()), label, fingerprint);
            }
        } catch (Exception failure) {
            log.warn("위험 알림 준비 실패 ({})", failure.getClass().getSimpleName());
        }
    }

    private List<String> enabledAlerts(User user, WeatherDto weather) {
        List<String> alerts = new ArrayList<>();
        if (user.isRainAlertEnabled() && weather.isRainRisk()) {
            alerts.add("비·눈 대비");
        }
        if (user.isTemperatureAlertEnabled() && weather.isTemperatureRisk()) {
            alerts.add("기온 주의");
        }
        if (user.isAirQualityAlertEnabled() && weather.isAirQualityRisk()) {
            alerts.add("대기질");
        }
        if (user.isWindAlertEnabled() && weather.isWindRisk()) {
            alerts.add("강풍");
        }
        if (weather.isUvRisk()) {
            alerts.add("자외선");
        }
        if (weather.isPollenRisk()) {
            alerts.add("꽃가루");
        }
        return alerts;
    }

    private WeatherPeriod currentPeriod() {
        int hour = LocalTime.now(clock.withZone(KOREA_ZONE)).getHour();
        if (hour < 11) return WeatherPeriod.MORNING;
        if (hour < 17) return WeatherPeriod.AFTERNOON;
        return WeatherPeriod.EVENING;
    }
}
