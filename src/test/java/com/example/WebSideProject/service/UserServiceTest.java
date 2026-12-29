package com.example.WebSideProject.service;

import com.example.WebSideProject.dto.UserDto;
import com.example.WebSideProject.Enum.WeatherPeriod;
import com.example.WebSideProject.entity.User;
import com.example.WebSideProject.entity.EmailVerificationChallenge;
import com.example.WebSideProject.event.SubscriptionWelcomeMailRequested;
import com.example.WebSideProject.repository.EmailVerificationChallengeRepository;
import com.example.WebSideProject.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceTest {

    @Test
    void registersEachDistinctRecipientFromCommaAndNewlineInput() {
        UserRepository repository = mock(UserRepository.class);
        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        UserService service = new UserService(repository, eventPublisher);
        UserDto.RegisterRequest request = request("first@example.com, second@example.com\nfirst@example.com");

        when(repository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(repository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        List<UserDto.Response> responses = service.registerAll(request, "one-platform-user");

        assertThat(responses).hasSize(2);
        assertThat(responses).extracting(UserDto.Response::getEmail)
                .containsExactly("first@example.com", "second@example.com");
        ArgumentCaptor<User> savedUsers = ArgumentCaptor.forClass(User.class);
        verify(repository, times(2)).save(savedUsers.capture());
        assertThat(savedUsers.getAllValues()).extracting(User::getCodersUserId).containsOnlyNulls();
        verify(eventPublisher, times(2)).publishEvent(any(SubscriptionWelcomeMailRequested.class));
    }

    @Test
    void rejectsInvalidRecipientBeforeSaving() {
        UserService service = new UserService(mock(UserRepository.class), mock(ApplicationEventPublisher.class));

        assertThatThrownBy(() -> service.registerAll(request("not-an-email"), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("올바른 이메일");
    }

    @Test
    void unsubscribesEveryDistinctEmail() {
        UserRepository repository = mock(UserRepository.class);
        UserService service = new UserService(repository, mock(ApplicationEventPublisher.class));
        User first = User.builder().name("첫 번째").email("first@example.com").nx(60).ny(127).build();
        User second = User.builder().name("두 번째").email("second@example.com").nx(60).ny(127).build();
        when(repository.findByEmail("first@example.com")).thenReturn(Optional.of(first));
        when(repository.findByEmail("second@example.com")).thenReturn(Optional.of(second));

        UserDto.UnsubscribeRequest request = new UserDto.UnsubscribeRequest();
        request.setEmail("first@example.com");
        request.setEmails(List.of("first@example.com", "second@example.com"));

        List<UserDto.Response> responses = service.unsubscribeAll(request, null);

        assertThat(responses).extracting(UserDto.Response::getEmail)
                .containsExactly("first@example.com", "second@example.com");
        assertThat(first.isSubscribed()).isFalse();
        assertThat(second.isSubscribed()).isFalse();
    }

    @Test
    void oneValidatedIdentityOwnsOnlyTheVerifiedRecipient() {
        UserRepository repository = mock(UserRepository.class);
        EmailVerificationService verificationService = mock(EmailVerificationService.class);
        UserService service = new UserService(repository, mock(ApplicationEventPublisher.class), verificationService);
        ReflectionTestUtils.setField(service, "codersIdentityRequired", true);
        when(repository.findByEmail(anyString())).thenReturn(Optional.empty());
        when(repository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(verificationService.consumeVerifiedEmail(
                eq("validated-google-user"), eq("verification-token"), eq("first@example.com")))
                .thenReturn("first@example.com");
        UserDto.RegisterRequest request = request("first@example.com");
        request.setVerificationToken("verification-token");

        List<UserDto.Response> responses = service.registerAll(
                request,
                "validated-google-user"
        );

        assertThat(responses).hasSize(1);
        ArgumentCaptor<User> users = ArgumentCaptor.forClass(User.class);
        verify(repository).save(users.capture());
        assertThat(users.getAllValues()).extracting(User::getOwnerId)
                .containsOnly("validated-google-user");
        assertThat(users.getAllValues()).extracting(User::getCodersUserId)
                .containsOnlyNulls();
    }

    @Test
    void anonymousSubscriptionUsesOnlyTheVerifiedEmailAddress() {
        UserRepository repository = mock(UserRepository.class);
        EmailVerificationService verificationService = mock(EmailVerificationService.class);
        UserService service = new UserService(repository, mock(ApplicationEventPublisher.class), verificationService);
        ReflectionTestUtils.setField(service, "emailVerificationRequired", true);
        when(repository.findByEmail("first@example.com")).thenReturn(Optional.empty());
        when(repository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(verificationService.consumeVerifiedEmail(
                isNull(), eq("verification-token"), eq("first@example.com")))
                .thenReturn("first@example.com");

        UserDto.RegisterRequest request = request("first@example.com");
        request.setVerificationToken("verification-token");

        List<UserDto.Response> responses = service.registerAll(request, null);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getEmail()).isEqualTo("first@example.com");
        ArgumentCaptor<User> savedUser = ArgumentCaptor.forClass(User.class);
        verify(repository).save(savedUser.capture());
        assertThat(savedUser.getValue().getOwnerId()).isNull();
    }

    @Test
    void anonymousUserCanSubscribeAfterRequestingAndConfirmingAnEmailCode() {
        UserRepository repository = mock(UserRepository.class);
        EmailVerificationChallengeRepository challenges = mock(EmailVerificationChallengeRepository.class);
        MailService mail = mock(MailService.class);
        EmailVerificationService verification = new EmailVerificationService(challenges, mail);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        UserService service = new UserService(repository, publisher, verification);
        ReflectionTestUtils.setField(service, "emailVerificationRequired", true);
        when(repository.findByEmail("first@example.com")).thenReturn(Optional.empty());
        when(repository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        verification.requestVerification(null, "First@Example.com");
        ArgumentCaptor<EmailVerificationChallenge> challengeCaptor = ArgumentCaptor.forClass(EmailVerificationChallenge.class);
        verify(challenges).save(challengeCaptor.capture());
        EmailVerificationChallenge challenge = challengeCaptor.getValue();
        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(mail).sendEmailVerificationMail(any(), eq("first@example.com"), codeCaptor.capture());
        when(challenges.findFirstByOwnerIdAndEmailOrderByCreatedAtDesc(challenge.getOwnerId(), "first@example.com"))
                .thenReturn(Optional.of(challenge));
        verification.confirmCode(null, "first@example.com", codeCaptor.getValue());

        UserDto.RegisterRequest request = request("first@example.com");
        request.setVerificationCode(codeCaptor.getValue());
        List<UserDto.Response> responses = service.registerAll(request, null);

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).getEmail()).isEqualTo("first@example.com");
        assertThat(challenge.isConsumed()).isTrue();
        verify(repository).save(any(User.class));
        verify(publisher).publishEvent(any(SubscriptionWelcomeMailRequested.class));
    }

    @Test
    void validatedIdentityCannotReplaceAnotherOwnersSubscription() {
        UserRepository repository = mock(UserRepository.class);
        EmailVerificationService verificationService = mock(EmailVerificationService.class);
        UserService service = new UserService(repository, mock(ApplicationEventPublisher.class), verificationService);
        ReflectionTestUtils.setField(service, "codersIdentityRequired", true);
        User owned = User.builder()
                .name("기존 사용자")
                .email("owned@example.com")
                .ownerId("original-owner")
                .locationName("서울")
                .nx(60)
                .ny(127)
                .build();
        when(repository.findByEmail("owned@example.com")).thenReturn(Optional.of(owned));
        when(verificationService.consumeVerifiedEmail(
                eq("different-owner"), eq("verification-token"), eq("owned@example.com")))
                .thenReturn("owned@example.com");
        UserDto.RegisterRequest request = request("owned@example.com");
        request.setVerificationToken("verification-token");

        assertThatThrownBy(() -> service.registerAll(request, "different-owner"))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("본인의 구독");
    }

    @Test
    void validatedIdentityCannotAttachASecondEmail() {
        UserRepository repository = mock(UserRepository.class);
        EmailVerificationService verificationService = mock(EmailVerificationService.class);
        UserService service = new UserService(repository, mock(ApplicationEventPublisher.class), verificationService);
        ReflectionTestUtils.setField(service, "codersIdentityRequired", true);
        User existing = User.builder()
                .name("기존 사용자")
                .email("first@example.com")
                .ownerId("validated-user")
                .nx(60)
                .ny(127)
                .build();
        when(repository.findOwnedForManagement(eq("validated-user"), any()))
                .thenReturn(java.util.List.of(existing));
        when(verificationService.consumeVerifiedEmail(
                eq("validated-user"), eq("verification-token"), eq("second@example.com")))
                .thenReturn("second@example.com");
        UserDto.RegisterRequest request = request("second@example.com");
        request.setVerificationToken("verification-token");

        assertThatThrownBy(() -> service.registerAll(request, "validated-user"))
                .isInstanceOf(SecurityException.class)
                .hasMessageContaining("이메일 하나만");
        verify(repository, never()).save(any(User.class));
    }

    @Test
    void deletesCurrentUsersStoredPersonalData() {
        UserRepository repository = mock(UserRepository.class);
        UserService service = new UserService(repository, mock(ApplicationEventPublisher.class));
        ReflectionTestUtils.setField(service, "codersIdentityRequired", true);
        User owned = User.builder()
                .name("삭제 사용자")
                .email("delete@example.com")
                .ownerId("validated-user")
                .nx(60)
                .ny(127)
                .build();
        when(repository.lockAllOwned("validated-user")).thenReturn(java.util.List.of(owned));

        service.deleteCurrentData("validated-user");

        verify(repository).deleteMailHistoriesByEmail("delete@example.com");
        verify(repository).delete(owned);
    }

    @Test
    void customNotificationSlotCanOnlyBeClaimedOncePerDay() {
        User user = User.builder()
                .name("알림 사용자")
                .email("schedule@example.com")
                .morningEnabled(true)
                .morningTime(LocalTime.of(7, 5))
                .nx(60)
                .ny(127)
                .build();
        LocalDate today = LocalDate.of(2026, 8, 26);

        assertThat(user.getMorningTime()).isEqualTo(LocalTime.of(7, 5));
        assertThat(user.claimScheduledMail(WeatherPeriod.MORNING, today)).isTrue();
        assertThat(user.claimScheduledMail(WeatherPeriod.MORNING, today)).isFalse();
        assertThat(user.claimScheduledMail(WeatherPeriod.MORNING, today.plusDays(1))).isTrue();
    }

    private UserDto.RegisterRequest request(String emails) {
        UserDto.RegisterRequest request = new UserDto.RegisterRequest();
        request.setName("날씨 사용자");
        request.setEmail(emails);
        request.setLocationName("서울특별시 중구");
        request.setNx(60);
        request.setNy(127);
        request.setPrivacyConsent(true);
        return request;
    }

    @Test
    void onlyAnActualChangeOfDeliveryAreaResetsTheAlertHistory() {
        User user = User.builder().locationName("서울 종로구").nx(60).ny(127).build();
        user.markSmartAlertSent("rain");
        user.updateLocation("서울 종로구", null, null, 60, 127);
        assertThat(user.hasReceivedSmartAlert("rain")).isTrue();
        user.updateLocation("서울 중구", null, null, 60, 127);
        assertThat(user.hasReceivedSmartAlert("rain")).isFalse();
        assertThat(user.getLastSmartAlertAt()).isNull();
        user.markSmartAlertSent("wind");
        user.updateLocation("서울 중구", null, null, 60, 126);
        assertThat(user.hasReceivedSmartAlert("wind")).isFalse();
    }

    @Test
    void rejectsMissingAndDuplicateActiveSlotsBeforeVerifyingOrWriting() {
        var repo = mock(UserRepository.class);
        var service = new UserService(repo, mock(ApplicationEventPublisher.class));
        var request = request("duplicate@example.test");
        request.setEveningEnabled(true);
        request.setEveningTime(request.getMorningTime());
        assertThatThrownBy(() -> service.registerAll(request,"owner")).hasMessageContaining("다른 수신 시각");
        request.setEveningTime(null);
        assertThatThrownBy(() -> service.registerAll(request,"owner")).hasMessageContaining("입력");
        org.mockito.Mockito.verifyNoInteractions(repo);
        var existing = User.builder().email("duplicate@example.test").ownerId("owner")
                .morningEnabled(true).morningTime(LocalTime.of(8,0)).build();
        when(repo.findOwnedForManagement(eq("owner"),any())).thenReturn(List.of(existing));
        var update = new UserDto.UpdateNotificationRequest();
        update.setMorningEnabled(true);
        update.setAfternoonEnabled(true);
        update.setMorningTime(update.getAfternoonTime());
        assertThatThrownBy(() -> service.updateNotificationTimes(update,"owner")).hasMessageContaining("다른 수신 시각");
        assertThat(existing.getMorningTime()).isEqualTo(LocalTime.of(8,0));
        update.setAfternoonEnabled(false);
        service.updateNotificationTimes(update,"owner");
        assertThat(existing.getMorningTime()).isEqualTo(update.getMorningTime());
    }
}
