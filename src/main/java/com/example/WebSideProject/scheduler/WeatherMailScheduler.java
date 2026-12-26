package com.example.WebSideProject.scheduler;

import com.example.WebSideProject.Enum.WeatherPeriod;
import com.example.WebSideProject.service.MailDispatchGate;
import com.example.WebSideProject.entity.User;
import com.example.WebSideProject.service.MailService;
import com.example.WebSideProject.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class WeatherMailScheduler {

    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");

    private final UserService userService;
    private final MailService mailService;

    // The local set keeps a slow preparation out of the queue on the next tick.
    // The cross-instance, persistent claim still belongs to MailDispatchGate.
    private record Pending(Long id, WeatherPeriod period, LocalDateTime due) {}
    private final java.util.Set<Pending> preparing = java.util.concurrent.ConcurrentHashMap.newKeySet();

    // A short lookback covers missed ticks and preparation failures. The row gate
    // claims each dated slot after rendering, even across concurrent schedulers.
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    @SchedulerLock(name = "weather-mail-custom-schedule", lockAtLeastFor = "PT5S", lockAtMostFor = "PT5M")
    public void sendScheduledWeatherMail() {
        LocalDateTime now = LocalDateTime.now(KOREA_ZONE).withSecond(0).withNano(0);
        runDue(now);
    }

    void runDue(LocalDateTime now) {
        LocalDateTime start = now.minusMinutes(MailDispatchGate.RECOVERY_MINUTES);
        for (WeatherPeriod period : WeatherPeriod.values()) {
            if (start.toLocalDate().isBefore(now.toLocalDate())) {
                sendDue(period, start.toLocalDate(), start.toLocalTime(), LocalTime.of(23, 59));
                sendDue(period, now.toLocalDate(), LocalTime.MIDNIGHT, now.toLocalTime());
            } else {
                sendDue(period, now.toLocalDate(), start.toLocalTime(), now.toLocalTime());
            }
        }
    }

    public void sendMorningWeatherMail() {
        sendWeatherMailByPeriod(WeatherPeriod.MORNING);
    }

    public void sendAfternoonWeatherMail() {
        sendWeatherMailByPeriod(WeatherPeriod.AFTERNOON);
    }

    public void sendEveningWeatherMail() {
        sendWeatherMailByPeriod(WeatherPeriod.EVENING);
    }

    public void sendDailyWeatherMail() {
        sendWeatherMailByPeriod(WeatherPeriod.MORNING);
    }

    public void sendAllWeatherMails() {
        for (WeatherPeriod period : WeatherPeriod.values()) {
            sendWeatherMailByPeriod(period);
        }
    }

    public void sendWeatherMailByPeriod(WeatherPeriod period) {
        long cursor = 0;
        while (true) {
            List<User> users = userService.activePage(cursor, false);
            if (users.isEmpty()) return;
            for (User user : users) {
                cursor = user.getId();
                if (user.isEnabledFor(period)) enqueue(user, period, null);
            }
        }
    }

    private void sendDue(WeatherPeriod period, LocalDate date, LocalTime start, LocalTime end) {
        long cursor = 0;
        while (true) {
            List<User> users = userService.duePage(period, date, start, end, cursor);
            if (users.isEmpty()) return;
            for (User user : users) {
                cursor = user.getId();
                LocalDateTime due = date.atTime(user.getNotificationTime(period));
                if (MailDispatchGate.eligibleSince(user, due)) enqueue(user, period, due);
            }
        }
    }

    private void enqueue(User user, WeatherPeriod period, LocalDateTime due) {
        var pending = new Pending(user.getId(), period, due);
        if (!preparing.add(pending)) return;
        try {
            mailService.sendScheduledMail(user, period, due).whenComplete((ignored, failure) -> {
                preparing.remove(pending);
                if (failure != null) log.warn("메일 작업 처리 오류 ({})", failure.getClass().getSimpleName());
            });
        } catch (RuntimeException failure) {
            preparing.remove(pending);
            log.warn("메일 작업 등록 실패 ({})", failure.getClass().getSimpleName());
        }
    }
}
