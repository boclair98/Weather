package com.example.WebSideProject.scheduler;

import com.example.WebSideProject.Enum.WeatherPeriod;
import com.example.WebSideProject.service.MailService;
import com.example.WebSideProject.service.UserService;
import com.example.WebSideProject.service.WeatherService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import com.example.WebSideProject.dto.WeatherDto;
import com.example.WebSideProject.entity.User;
import java.util.List;
import static org.mockito.Mockito.*;

class SmartWeatherAlertSchedulerTest {
    @Test
    void targetsActualRiskHourRespectsSmartSettingsAndAvoidsRepeatingTheSameAlert() {
        var service = mock(WeatherService.class);
        var mail = mock(MailService.class);
        var users = mock(UserService.class);
        var scheduler = new SmartWeatherAlertScheduler(service, users, mail);
        var user = User.builder().smartAlertEnabled(true).rainAlertEnabled(true).build();
        ReflectionTestUtils.setField(user, "id", 27L);
        ReflectionTestUtils.setField(scheduler, "clock",
                Clock.fixed(Instant.parse("2026-10-24T08:15:00Z"), ZoneOffset.UTC));
        var dry = WeatherDto.builder().date("20261024").time("1800").pty("0").tmp("15").pop("10").build();
        var wet = dry.toBuilder().time("1900").pty("3").build();
        var snapshot = mock(com.example.WebSideProject.dto.HourlyWeatherDto.class);
        when(users.activePage(0, true)).thenReturn(List.of(user));
        when(users.activePage(27, true)).thenReturn(List.of());
        when(service.getAlertWindow(user, WeatherPeriod.EVENING))
                .thenReturn(new WeatherService.AlertWindow(List.of(dry, wet), "-", snapshot));
        scheduler.sendSmartWeatherAlerts();
        String tag = "20261024:EVENING:비·눈 대비";
        verify(mail).sendSmartAlertMail(user, new WeatherService.MailEdition(wet, snapshot), "19시 비·눈 대비", tag);
        user.markSmartAlertSent(tag);
        scheduler.sendSmartWeatherAlerts();
        user.markSmartAlertSent("previous");
        user.updateSmartAlerts(true, false, false, false, false);
        scheduler.sendSmartWeatherAlerts();
        verifyNoMoreInteractions(mail);
        when(service.getAlertWindow(user, WeatherPeriod.EVENING))
                .thenReturn(new WeatherService.AlertWindow(List.of(dry, wet), "한파주의보", snapshot));
        scheduler.sendSmartWeatherAlerts();
        verify(mail).sendSmartAlertMail(eq(user), eq(new WeatherService.MailEdition(dry, snapshot)),
                eq("한파주의보"), eq("20261024:EVENING:한파주의보"));
        user.updateSmartAlerts(false, false, false, false, false);
        scheduler.sendSmartWeatherAlerts();
        verifyNoMoreInteractions(mail);
    }

    @Test
    void selectsAfternoonAndEveningByKoreanTimeWithAUtcClock() {
        SmartWeatherAlertScheduler scheduler = new SmartWeatherAlertScheduler(
                mock(WeatherService.class), mock(UserService.class), mock(MailService.class));
        ReflectionTestUtils.setField(scheduler, "clock",
                Clock.fixed(Instant.parse("2026-10-23T02:00:00Z"), ZoneOffset.UTC));
        WeatherPeriod afternoon = ReflectionTestUtils.invokeMethod(scheduler, "currentPeriod");
        assertThat(afternoon).isEqualTo(WeatherPeriod.AFTERNOON);

        ReflectionTestUtils.setField(scheduler, "clock",
                Clock.fixed(Instant.parse("2026-10-23T08:00:00Z"), ZoneOffset.UTC));
        WeatherPeriod evening = ReflectionTestUtils.invokeMethod(scheduler, "currentPeriod");
        assertThat(evening).isEqualTo(WeatherPeriod.EVENING);
    }
}
