package com.example.WebSideProject.controller;

import com.example.WebSideProject.entity.User;
import com.example.WebSideProject.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.time.LocalTime;
import java.time.LocalDateTime;
import java.time.ZoneId;
import com.example.WebSideProject.service.MailDispatchGate;
import com.example.WebSideProject.service.UserService;
import com.example.WebSideProject.Enum.WeatherPeriod;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SubscriptionDeliveryControllerIntegrationTest {

    private static final String TEST_EMAIL = "delivery-overview-test@example.com";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;

    @Autowired MailDispatchGate gate;
    @Autowired UserService userService;
    @Autowired com.example.WebSideProject.service.WeatherMailHistoryService history;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Test
    void uncertainDeliveryIsVisibleToOwnerAndAdminAndRemainsReadableOnRollback() throws Exception {
        var owner = userRepository.saveAndFlush(User.builder().name("시나리오").email(TEST_EMAIL)
                .ownerId("delivery-owner-test").nx(60).ny(127).locationName("서울").build());
        var point = com.example.WebSideProject.dto.WeatherDto.builder().periodLabel("저녁").build();
        try {
            history.recordUnknown(owner, point, new IllegalStateException("sensitive response"));
            assertThat(jdbc.queryForObject(
                    "select status from weather_mail_histories where user_email=? and delivery_uncertain=true",
                    String.class, TEST_EMAIL)).isEqualTo("FAILED");
            assertThat(history.getRecentHistories(TEST_EMAIL)).singleElement().satisfies(attempt -> {
                assertThat(attempt.getStatus()).isEqualTo(com.example.WebSideProject.Enum.MailSendStatus.UNKNOWN);
                assertThat(attempt.getErrorMessage()).doesNotContain("sensitive");
            });
            mockMvc.perform(get("/api/users/me/delivery").header("X-Coders-User", "delivery-owner-test"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.recentAttempts[0].status").value("UNKNOWN"));
        } finally {
            userService.deleteCurrentData("delivery-owner-test");
        }
    }

    @Test
    void deletesEveryOwnedAddressAndHistoryWithoutTouchingAnotherOwnersLegacyIdentifier() {
        String owner = "multi-legacy";
        int index = 0;
        for (var user : List.of(
                User.builder().name("첫째").ownerId(owner).email("first@example.test").nx(60).ny(127).build(),
                User.builder().name("둘째").ownerId(owner).email("second@example.test").nx(61).ny(125).build(),
                User.builder().name("다른 소유자").ownerId("separate").codersUserId(owner)
                        .email("third@example.test").nx(60).ny(127).build())) {
            var saved = userRepository.saveAndFlush(user);
            history.recordPreparationFailure(saved, WeatherPeriod.MORNING, new IllegalStateException());
            if (index++ == 2) assertThat(user.isOwnedBy(owner)).isFalse();
        }
        try {
            userService.deleteCurrentData(owner);
            for (String address : List.of("first@example.test","second@example.test")) {
                assertThat(userRepository.findByEmail(address)).isEmpty();
                assertThat(history.getRecentHistories(address)).isEmpty();
            }
            assertThat(userService.findCurrentSubscription(owner)).isEmpty();
            assertThat(userService.findCurrentSubscription("separate")).isPresent();
            assertThat(history.getRecentHistories("third@example.test")).hasSize(1);
        } finally {
            userService.deleteCurrentData(owner);
            userService.deleteCurrentData("separate");
        }
    }

    @Test
    void stopsAllOwnedRecipientsAndResumesOnlyThePausedOnes() {
        String owner = "group-delivery-owner";
        try {
            var first = userRepository.saveAndFlush(User.builder().name("첫째").ownerId(owner)
                    .email("group-first@example.test").nx(60).ny(127).smartAlertEnabled(true).build());
            var second = userRepository.saveAndFlush(User.builder().name("둘째").codersUserId(owner)
                    .email("group-second@example.test").nx(60).ny(127).smartAlertEnabled(true).build());
            var other = userRepository.saveAndFlush(User.builder().name("다른 계정").ownerId("different-owner")
                    .email("independent@example.test").nx(60).ny(127).smartAlertEnabled(true).build());
            userService.setPaused(owner, true);
            for (var prior : List.of(first, second)) {
                assertThat(userRepository.findById(prior.getId()).orElseThrow().isPaused()).isTrue();
                assertThat(gate.claim(prior, MailDispatchGate.Slot.welcome())).isFalse();
            }
            assertThat(userService.activePage(0, true)).extracting(User::getId)
                    .contains(other.getId()).doesNotContain(first.getId(), second.getId());
            userService.unsubscribeByToken(first.getUnsubscribeToken());
            assertThat(userService.findCurrentSubscription(owner).orElseThrow().getEmail()).isEqualTo(second.getEmail());
            userService.setPaused(owner, false);
            assertThat(userRepository.findById(first.getId()).orElseThrow().isSubscribed()).isFalse();
            assertThat(userRepository.findById(second.getId()).orElseThrow().isSubscribed()).isTrue();
            userService.unsubscribeCurrent(owner);
            assertThat(userService.activePage(0, false)).extracting(User::getId)
                    .contains(other.getId()).doesNotContain(first.getId(), second.getId());
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> userService.setPaused(owner, false))
                    .isInstanceOf(IllegalArgumentException.class);
        } finally {
            userService.deleteCurrentData(owner);
            userService.deleteCurrentData("different-owner");
        }
    }

    @Test
    void firstLegacyLinkIsPersistedAndInvalidatesAStaleQueuedMessage() {
        var saved = userRepository.saveAndFlush(User.builder().name("예전 구독").email(TEST_EMAIL)
                .ownerId("delivery-owner-test").nx(60).ny(127).build());
        jdbc.update("update users set unsubscribe_token = null where id = ?", saved.getId());
        var snapshot = userRepository.findById(saved.getId()).orElseThrow();
        assertThat(snapshot.getUnsubscribeToken() == null).isTrue();
        var repaired = gate.repairUnsubscribeLink(snapshot);
        assertThat(repaired.getUnsubscribeToken() != null).isTrue();
        assertThat(userRepository.findByUnsubscribeToken(repaired.getUnsubscribeToken()).isPresent()).isTrue();
        var second = gate.repairUnsubscribeLink(snapshot);
        assertThat(second.getUnsubscribeToken().equals(repaired.getUnsubscribeToken())).isTrue();
        assertThat(gate.claim(snapshot, MailDispatchGate.Slot.welcome())).isFalse();
        assertThat(gate.claim(repaired, MailDispatchGate.Slot.welcome())).isTrue();
        userService.unsubscribeByToken(repaired.getUnsubscribeToken());
        assertThat(gate.repairUnsubscribeLink(snapshot)).isNull();
        assertThat(gate.claim(repaired, MailDispatchGate.Slot.welcome())).isFalse();
    }

    @Test
    void legacyResumeRequiresThePausedOwnerAndCannotUndoAnUnsubscribe() throws Exception {
        var owner = "delivery-owner-test";
        String resume = "/api/users/resubscribe";
        var saved = userRepository.saveAndFlush(User.builder().name("구독자").email(TEST_EMAIL)
                .ownerId(owner).nx(60).ny(127).build());
        userService.setPaused(owner, true);
        mockMvc.perform(patch(resume).param("email", TEST_EMAIL).header("X-Coders-User", owner))
                .andExpect(status().isOk());
        assertThat(userRepository.findById(saved.getId()).orElseThrow().isSubscribed()).isTrue();
        userService.unsubscribeByToken(saved.getUnsubscribeToken());
        mockMvc.perform(patch(resume).param("email", TEST_EMAIL).header("X-Coders-User", owner))
                .andExpect(status().isBadRequest());
        assertThat(userRepository.findById(saved.getId()).orElseThrow().isSubscribed()).isFalse();
        assertThat(gate.claim(saved, MailDispatchGate.Slot.welcome())).isFalse();

        var second = userRepository.saveAndFlush(User.builder().name("구독자").email("second-resume@example.test")
                .ownerId(owner).nx(60).ny(127).build());
        try {
            userService.setPaused(owner, true);
            mockMvc.perform(patch(resume).param("email", second.getEmail()).header("X-Coders-User", "different"))
                    .andExpect(status().isForbidden());
            assertThat(userRepository.findById(second.getId()).orElseThrow().isPaused()).isTrue();
            userService.unsubscribeCurrent(owner);
            mockMvc.perform(patch(resume).param("email", second.getEmail()).header("X-Coders-User", owner))
                    .andExpect(status().isBadRequest());
            assertThat(gate.claim(second, MailDispatchGate.Slot.welcome())).isFalse();
        } finally {
            userService.deleteCurrentData(owner);
        }
    }

    @Test
    void legacyResubscriptionAndCancellationOverrideAnObsoletePausedFlag() {
        var saved = userRepository.saveAndFlush(User.builder().name("테스트").email(TEST_EMAIL)
                .ownerId("delivery-owner-test").nx(60).ny(127).morningEnabled(true).build());
        userService.setPaused("delivery-owner-test", true);
        jdbc.update("update users set subscribed=true where id=?", saved.getId());
        var active = userRepository.findById(saved.getId()).orElseThrow();
        assertThat(active.isPaused()).isFalse();
        assertThat(gate.claim(active, MailDispatchGate.Slot.welcome())).isTrue();
        jdbc.update("update users set subscribed=false,unsubscribed_at=current_timestamp where id=?", saved.getId());
        var stopped = userRepository.findById(saved.getId()).orElseThrow();
        assertThat(stopped.isPaused()).isFalse();
        assertThat(gate.claim(stopped, MailDispatchGate.Slot.welcome())).isFalse();
        org.assertj.core.api.Assertions.assertThatThrownBy(stopped::resume).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void delayedWorkersCloseAnExpiredSlotOnceWithoutSending() throws Exception {
        var due = LocalDateTime.now(ZoneId.of("Asia/Seoul")).minusMinutes(6).withSecond(0).withNano(0);
        assertThat(MailDispatchGate.expiredAt(due, due.plusMinutes(5).plusSeconds(59))).isFalse();
        assertThat(MailDispatchGate.expiredAt(due, due.plusMinutes(6))).isTrue();
        var user = User.builder().name("지연검사").email(TEST_EMAIL).ownerId("delivery-owner-test")
                .nx(60).ny(127).morningEnabled(true).morningTime(due.toLocalTime()).build();
        userRepository.save(user);
        org.springframework.test.util.ReflectionTestUtils.setField(user, "deliveryChangedAt", due.minusHours(1));
        var queued = userRepository.saveAndFlush(user);
        var slot = MailDispatchGate.Slot.scheduled(WeatherPeriod.MORNING, due);
        var workers = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var earlyCheck = workers.submit(() -> gate.closeExpired(queued, slot));
            var lateCheck = workers.submit(() -> gate.claim(queued, slot));
            earlyCheck.get();
            assertThat(lateCheck.get()).isFalse();
            assertThat(history.getRecentHistories(TEST_EMAIL)).singleElement().satisfies(attempt -> {
                assertThat(attempt.getStatus()).isEqualTo(com.example.WebSideProject.Enum.MailSendStatus.FAILED);
                assertThat(attempt.getErrorMessage()).contains("시간 초과");
            });
            assertThat(userRepository.findByEmail(TEST_EMAIL).orElseThrow().getLastMorningMailDate())
                    .isEqualTo(due.toLocalDate());
        } finally {
            workers.shutdownNow();
            userService.deleteCurrentData("delivery-owner-test");
        }
    }

    @Test
    void twoSchedulersCanOnlyClaimOneSlotAndPauseInvalidatesAlreadyQueuedMail() throws Exception {
        LocalDateTime due = LocalDateTime.now(ZoneId.of("Asia/Seoul")).withSecond(0).withNano(0).minusMinutes(1);
        User user = User.builder().name("테스트").email(TEST_EMAIL).ownerId("delivery-owner-test").nx(60).ny(127)
                .morningEnabled(true).morningTime(due.toLocalTime()).smartAlertEnabled(true).build();
        userRepository.save(user);
        org.springframework.test.util.ReflectionTestUtils.setField(user, "deliveryChangedAt", due.minusHours(1));
        User queued = userRepository.saveAndFlush(user);
        assertThat(userService.duePage(WeatherPeriod.MORNING, due.toLocalDate(), due.toLocalTime(),
                due.toLocalTime(), 0)).extracting(User::getId).contains(queued.getId());
        var modified = userRepository.findById(queued.getId()).orElseThrow();
        modified.updateSmartAlerts(true, false, true, true, true);
        userRepository.saveAndFlush(modified);
        assertThat(gate.claim(queued, MailDispatchGate.Slot.alert("rain"))).isFalse();
        var slot = MailDispatchGate.Slot.scheduled(WeatherPeriod.MORNING, due);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> gate.claim(queued, slot));
            var second = pool.submit(() -> gate.claim(queued, slot));
            assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
        } finally {
            pool.shutdownNow();
        }
        assertThat(userService.duePage(WeatherPeriod.MORNING, due.toLocalDate(), due.toLocalTime(),
                due.toLocalTime(), 0)).isEmpty();
        assertThat(gate.claim(modified, MailDispatchGate.Slot.alert("same"))).isTrue();
        assertThat(gate.claim(modified, MailDispatchGate.Slot.alert("same"))).isFalse();

        mockMvc.perform(patch("/api/users/me/pause?paused=true").header("X-Coders-User", "delivery-owner-test"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paused").value(true));
        assertThat(gate.claim(queued, MailDispatchGate.Slot.welcome())).isFalse();
        assertThat(gate.claim(queued, MailDispatchGate.Slot.alert("new"))).isFalse();
        userService.setPaused("delivery-owner-test", false);
        assertThat(gate.claim(queued, MailDispatchGate.Slot.welcome())).isFalse();
        User latest = userRepository.findByEmail(TEST_EMAIL).orElseThrow();
        assertThat(gate.claim(latest, MailDispatchGate.Slot.welcome())).isTrue();
        mockMvc.perform(get("/api/users/unsubscribe").param("token", latest.getUnsubscribeToken()))
                .andExpect(status().isOk());
        assertThat(userRepository.findByEmail(TEST_EMAIL).orElseThrow().isSubscribed()).isTrue();
        userService.unsubscribeCurrent("delivery-owner-test");
        assertThat(gate.claim(latest, MailDispatchGate.Slot.welcome())).isFalse();
        userService.deleteCurrentData("delivery-owner-test");
        assertThat(gate.claim(latest, MailDispatchGate.Slot.welcome())).isFalse();
    }

    @AfterEach
    void cleanUp() {
        userRepository.findByEmail(TEST_EMAIL).ifPresent(userRepository::delete);
    }

    @Test
    void ownerCanReadOwnNextDeliveryButAnonymousVisitorCannot() throws Exception {
        userRepository.save(User.builder()
                .name("테스트 구독자")
                .email(TEST_EMAIL)
                .ownerId("delivery-owner-test")
                .locationName("서울 강남역")
                .nx(61).ny(125)
                .morningEnabled(true)
                .morningTime(LocalTime.of(7, 30))
                .build());

        mockMvc.perform(get("/api/users/me/delivery")
                        .header("X-Coders-User", "delivery-owner-test"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.nextScheduledAt", notNullValue()))
                .andExpect(jsonPath("$.timezone").value("Asia/Seoul"));

        mockMvc.perform(get("/api/users/me/delivery"))
                .andExpect(status().isForbidden());
    }
}
