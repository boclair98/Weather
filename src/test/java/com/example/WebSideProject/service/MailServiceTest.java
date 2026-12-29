package com.example.WebSideProject.service;

import com.example.WebSideProject.dto.HourlyWeatherDto;
import com.example.WebSideProject.dto.WeatherDto;
import com.example.WebSideProject.Enum.WeatherPeriod;
import java.time.LocalDateTime;
import com.example.WebSideProject.entity.User;
import jakarta.mail.Session;
import jakarta.mail.Part;
import jakarta.mail.Multipart;
import jakarta.mail.internet.ContentType;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.io.ByteArrayOutputStream;
import java.io.ByteArrayInputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class MailServiceTest {
    @Test
    void assemblesUtf8PlainAndHtmlAlternativesWithoutASmtpConnection() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(message);
        WeatherService weatherService = mock(WeatherService.class);
        WeatherMailHistoryService histories = mock(WeatherMailHistoryService.class);
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode("HTML");
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        MailDispatchGate gate = mock(MailDispatchGate.class);
        when(gate.claim(any(), any())).thenReturn(true);
        MailService service = new MailService(sender, engine, histories, weatherService, gate);
        ReflectionTestUtils.setField(service, "appBaseUrl", "https://weather.coders.kr");
        ReflectionTestUtils.setField(service, "clock", Clock.fixed(Instant.parse("2026-10-23T05:30:00Z"), ZoneOffset.UTC));
        User user = User.builder().email("preview@example.com").name("미리보기").locationName("강남역").nx(61).ny(125).build();
        ReflectionTestUtils.setField(user, "unsubscribeToken", "preview-only");
        WeatherDto weather = WeatherDto.builder().date("20261024").time("0900").sky("1").pty("0").tmp("15").pop("10").build();

        service.sendWeatherMail(user, new WeatherService.MailEdition(weather, null));

        verifyNoInteractions(weatherService);
        verify(sender).send(message);
        verify(histories).recordSuccess(user, weather);
        message.saveChanges();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        message.writeTo(bytes);
        // Round-trip the actual wire encoding, then inspect MIME metadata and
        // decoded text. Never include whole bodies or token URLs in failures.
        MimeMessage decoded = new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(bytes.toByteArray()));
        Part alternatives = findPart(decoded, "multipart/alternative");
        assertThat(alternatives != null).as("Contains a multipart/alternative container").isTrue();
        assertThat(((Multipart) alternatives.getContent()).getCount()).isEqualTo(2);
        Part plainPart = findPart(decoded, "text/plain");
        Part htmlPart = findPart(decoded, "text/html");
        assertThat(plainPart != null && htmlPart != null).as("Contains plain and HTML alternatives").isTrue();
        assertThat(new ContentType(plainPart.getContentType()).getParameter("charset")).isEqualToIgnoringCase("UTF-8");
        assertThat(new ContentType(htmlPart.getContentType()).getParameter("charset")).isEqualToIgnoringCase("UTF-8");
        String plain = (String) plainPart.getContent();
        String html = (String) htmlPart.getContent();
        assertThat(plain.contains("날씨한편") && plain.contains("강남역") && plain.contains("내일의 핵심"))
                .as("Decoded plain alternative preserves Korean letter content").isTrue();
        assertThat(html.contains("날씨한편") && html.contains("강남역") && html.contains("내일의 날씨 편지"))
                .as("Decoded HTML alternative preserves Korean letter content").isTrue();
        assertThat(decoded.getSubject()).contains("날씨한편", "강남역", "10월 24일");
    }

    @Test
    void sendsTheSameSnowReadingAsTheAlertSubjectEvenIfTheCacheHasSinceChanged() throws Exception {
        var sender = mock(JavaMailSender.class);
        var message = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(message);
        var source = mock(WeatherService.class);
        var history = mock(WeatherMailHistoryService.class);
        var gate = mock(MailDispatchGate.class);
        var engine = new SpringTemplateEngine();
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        engine.setTemplateResolver(resolver);
        var service = new MailService(sender, engine, history, source, gate);
        ReflectionTestUtils.setField(service, "clock", Clock.fixed(Instant.parse("2026-10-23T08:15:00Z"), ZoneOffset.UTC));
        ReflectionTestUtils.setField(service, "appBaseUrl", "https://weather.coders.kr");
        var user = User.builder().email("preview@example.test").name("테스트").locationName("강남역").nx(61).ny(125).build();
        ReflectionTestUtils.setField(user, "unsubscribeToken", "preview-only");
        var selected = WeatherDto.builder().date("20261023").time("1800").sky("4").pty("3")
                .tmp("-5").pop("75").wsd("9").build();
        var snapshot = new HourlyWeatherDto("강남역", "2026-10-23", "", "", null, null, 75,
                List.of(new HourlyWeatherDto.Hour("18:00", -5, 75, "눈", 80, 9.0, "흐림")), null);
        var corrected = new HourlyWeatherDto("강남역", "2026-10-23", "", "", null, null, 0,
                List.of(new HourlyWeatherDto.Hour("18:00", 1, 0, "없음", 50, 1.0, "맑음")), null);
        when(source.getHourlyWeather(61, 125, "강남역", 0)).thenReturn(corrected);
        String key = "20261023:EVENING:비·눈 대비";
        when(gate.claim(user, MailDispatchGate.Slot.alert(key))).thenReturn(true);

        service.sendSmartAlertMail(user, new WeatherService.MailEdition(selected, snapshot), "18시 비·눈 대비 · 19시 강풍", key);

        verifyNoInteractions(source);
        verify(gate).claim(user, MailDispatchGate.Slot.alert(key));
        verify(sender).send(message);
        verify(history).recordSuccess(user, selected);
        message.saveChanges();
        assertThat(message.getSubject()).contains("18시 비·눈 대비");
        for (String type : List.of("text/plain", "text/html")) {
            String body = (String) findPart(message, type).getContent();
            assertThat(body).contains("18시 비·눈 대비 · 19시 강풍", "#manage-subscription", "#forecast?location=",
                    "nx=61", "ny=125", "date=20261023", "hour=18");
            assertThat(body.contains("흐림 · 눈") && body.contains("방수 겉옷")
                    && body.contains("강수 75%") && !body.contains("맑음")).as(type).isTrue();
        }
    }

    @Test
    void stillBuildsTheAdminLetterWhenTheHourlyProviderFails() {
        JavaMailSender sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenReturn(new MimeMessage(Session.getInstance(new Properties())));
        WeatherService weatherService = mock(WeatherService.class);
        when(weatherService.getHourlyWeather(anyInt(), anyInt(), anyString(), anyInt())).thenThrow(new IllegalStateException("offline"));
        WeatherMailHistoryService histories = mock(WeatherMailHistoryService.class);
        SpringTemplateEngine engine = mock(SpringTemplateEngine.class);
        when(engine.process(eq("weather-mail"), any(org.thymeleaf.context.IContext.class))).thenReturn("<p>확인된 예보</p>");
        MailDispatchGate gate = mock(MailDispatchGate.class);
        when(gate.claim(any(), any())).thenReturn(true);
        MailService service = new MailService(sender, engine, histories, weatherService, gate);
        ReflectionTestUtils.setField(service, "appBaseUrl", "https://weather.coders.kr");
        ReflectionTestUtils.setField(service, "clock", Clock.fixed(Instant.parse("2026-10-23T05:30:00Z"), ZoneOffset.UTC));
        User user = User.builder().email("preview@example.com").name("미리보기").locationName("강남역").nx(61).ny(125).build();
        WeatherDto weather = WeatherDto.builder().date("20261023").time("1500").tmp("15").build();

        service.sendAdminPreview(user, weather);

        verify(weatherService).getHourlyWeather(61, 125, "강남역", 0);
        verify(sender).send(any(MimeMessage.class));
        verifyNoInteractions(histories);
    }

    @Test
    void skipsObsoleteVerificationAndChecksTheCurrentIdAtDispatch() {
        var sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenAnswer(i -> new MimeMessage(Session.getInstance(new Properties())));
        var engine = mock(SpringTemplateEngine.class);
        when(engine.process(eq("email-verification-mail"), any(org.thymeleaf.context.IContext.class))).thenReturn("확인");
        var gate = mock(MailDispatchGate.class);
        var service = new MailService(sender, engine, mock(WeatherMailHistoryService.class), mock(WeatherService.class), gate);
        when(gate.verificationPending(2L, "new@example.test")).thenReturn(true);
        service.sendEmailVerificationMail(1L, "old@example.test", "012345");
        verify(sender, never()).send(any(MimeMessage.class));
        service.sendEmailVerificationMail(2L, "new@example.test", "012345");
        verify(sender).send(any(MimeMessage.class));
    }

    @Test
    void retriesPreparationBeforeClaimAndNeverConfirmsOrResendsAfterAmbiguousTransport() {
        var sender = mock(JavaMailSender.class);
        when(sender.createMimeMessage()).thenAnswer(i -> new MimeMessage(Session.getInstance(new Properties())));
        doThrow(new org.springframework.mail.MailSendException("reply lost")).when(sender).send(any(MimeMessage.class));
        var engine = mock(SpringTemplateEngine.class);
        when(engine.process(eq("weather-mail"), any(org.thymeleaf.context.IContext.class))).thenReturn("날씨");
        var histories = mock(WeatherMailHistoryService.class);
        var gate = mock(MailDispatchGate.class);
        var source = mock(WeatherService.class);
        var period = WeatherPeriod.MORNING;
        var due = LocalDateTime.of(2026,10,23,9,0);
        var user = User.builder().name("모의").email("fixture@example.test").nx(60).ny(127).build();
        var point = WeatherDto.builder().date("20261023").time("0900").tmp("5").build();
        var service = new MailService(sender, engine, histories, source, gate);
        ReflectionTestUtils.setField(service, "clock", Clock.fixed(Instant.parse("2026-10-23T00:01:00Z"), ZoneOffset.UTC));
        when(source.getDeliveryWeather(user, period)).thenThrow(new IllegalStateException()).thenReturn(new WeatherService.MailEdition(point, null));
        when(gate.claim(user, MailDispatchGate.Slot.scheduled(period, due))).thenReturn(true, false);
        service.sendScheduledMail(user, period, due).join();
        verifyNoInteractions(histories, gate);
        service.sendScheduledMail(user, period, due).join();
        service.sendScheduledMail(user, period, due).join();
        verify(sender, times(1)).send(any(MimeMessage.class));
        verify(source, never()).getHourlyWeather(anyInt(), anyInt(), any(), anyInt());
        verify(histories).recordUnknown(eq(user), eq(point), any(org.springframework.mail.MailSendException.class));
        verifyNoMoreInteractions(histories);
    }

    @Test
    void skipsForecastAndSmtpForAJobAlreadyExpiredInTheQueue() {
        var sender = mock(JavaMailSender.class);
        var gate = mock(MailDispatchGate.class);
        var source = mock(WeatherService.class);
        var service = new MailService(sender, mock(SpringTemplateEngine.class), mock(WeatherMailHistoryService.class), source, gate);
        var due = LocalDateTime.of(2026, 10, 23, 9, 0);
        var user = User.builder().email("fixture@example.test").nx(60).ny(127).build();
        ReflectionTestUtils.setField(service, "clock", Clock.fixed(Instant.parse("2026-10-23T00:06:00Z"), ZoneOffset.UTC));
        service.sendScheduledMail(user, WeatherPeriod.MORNING, due).join();
        verify(gate).closeExpired(user, MailDispatchGate.Slot.scheduled(WeatherPeriod.MORNING, due));
        verifyNoInteractions(sender, source);
    }

    @Test
    void recordsTerminalPreparationFailureWithoutInventingAForecast() {
        var sender = mock(JavaMailSender.class);
        var histories = mock(WeatherMailHistoryService.class);
        var gate = mock(MailDispatchGate.class);
        var source = mock(WeatherService.class);
        var due = LocalDateTime.of(2026,10,23,9,0);
        var period = WeatherPeriod.MORNING;
        var user = User.builder().email("fixture@example.test").nx(60).ny(127).build();
        var service = new MailService(sender, mock(SpringTemplateEngine.class), histories, source, gate);
        ReflectionTestUtils.setField(service, "clock", Clock.fixed(Instant.parse("2026-10-23T00:05:01Z"), ZoneOffset.UTC));
        when(source.getDeliveryWeather(user, period)).thenThrow(new IllegalStateException());
        when(gate.claim(user, MailDispatchGate.Slot.scheduled(period, due))).thenReturn(true, false);
        service.sendScheduledMail(user, period, due).join();
        service.sendScheduledMail(user, period, due).join();
        verifyNoInteractions(sender);
        verify(histories).recordPreparationFailure(eq(user), eq(period), any(IllegalStateException.class));
        verifyNoMoreInteractions(histories);
    }

    @Test
    void adminPreviewHasNoUnsubscribeLinkOrSubscriptionHistory() throws Exception {
        var sender = mock(JavaMailSender.class);
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(message);
        var histories = mock(WeatherMailHistoryService.class);
        var gate = mock(MailDispatchGate.class);
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        var service = new MailService(sender, engine, histories, mock(WeatherService.class), gate);
        ReflectionTestUtils.setField(service, "appBaseUrl", "https://weather.example.test");
        var user = User.builder().email("fixture@example.test").nx(60).ny(127).build();
        service.sendAdminPreview(user, WeatherDto.builder().date("20261023").time("0900").tmp("5").build());
        verify(sender).send(message);
        verifyNoInteractions(histories, gate);
        message.saveChanges();
        for (String type : java.util.List.of("text/plain","text/html")) {
            String body = (String) findPart(message, type).getContent();
            assertThat(body.contains("테스트 메일") && !body.contains("unsubscribe")).isTrue();
        }
    }

    private Part findPart(Part part, String mimeType) throws Exception {
        if (part.isMimeType(mimeType)) return part;
        if (part.isMimeType("multipart/*")) {
            Multipart multipart = (Multipart) part.getContent();
            for (int i = 0; i < multipart.getCount(); i++) {
                Part found = findPart(multipart.getBodyPart(i), mimeType);
                if (found != null) return found;
            }
        }
        return null;
    }

    @Test
    void forecastLinkUsesOnlyTheDistrictAndGrid() {
        var service = new MailService(null, null, null, null, null);
        ReflectionTestUtils.setField(service, "appBaseUrl", "https://weather.coders.kr");
        var user = User.builder().email("sender@example.test").locationName("내 집 · 대전 유성구 대학로 123")
                .nx(67).ny(101).build();
        String link = service.forecastUrl(user, WeatherDto.builder().date("20261230").time("0900").build());
        assertThat(java.net.URLDecoder.decode(link, java.nio.charset.StandardCharsets.UTF_8))
                .isEqualTo("https://weather.coders.kr#forecast?location=대전 유성구&nx=67&ny=101&date=20261230&hour=09");
    }

    @Test
    void preparationFailureIsVisibleInDeliveryHistoryAndSendsNothing() {
        var service = mock(WeatherService.class);
        var sender = mock(MailService.class);
        var history = mock(WeatherMailHistoryService.class);
        var user = User.builder().email("owner@example.test").nx(60).ny(127).build();
        var failure = new IllegalStateException("no forecast");
        when(service.getDeliveryWeather(user, null)).thenThrow(failure);
        var listener = new com.example.WebSideProject.event.SubscriptionWelcomeMailListener(service, sender, history);
        listener.sendWelcomeWeatherMail(new com.example.WebSideProject.event.SubscriptionWelcomeMailRequested(user));
        verify(history).recordPreparationFailure(org.mockito.ArgumentMatchers.eq(user), org.mockito.ArgumentMatchers.notNull(),
                org.mockito.ArgumentMatchers.same(failure));
        verifyNoInteractions(sender);
    }
}
