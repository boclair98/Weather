package com.example.WebSideProject.service;

import com.example.WebSideProject.entity.EmailVerificationChallenge;
import com.example.WebSideProject.repository.EmailVerificationChallengeRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
class VerificationLifecycleIntegrationTest {
    private static final String OWNER = "local-challenge-fixture";
    private static final String ADDRESS = "account@example.test";
    @Autowired PlatformTransactionManager transactions;
    @Autowired EmailVerificationChallengeRepository challenges;
    @Autowired MailDispatchGate gate;
    @Autowired UserService users;
    @Autowired JdbcTemplate jdbc;
    private final MailService mail = mock(MailService.class);

    @AfterEach
    void removeTestChallenge() {
        users.deleteCurrentData(OWNER);
    }

    @Test
    void concurrentFirstRequestsCommitOnlyOneActiveCodeAndOneMail() throws Exception {
        var service = new EmailVerificationService(challenges, mail);
        var tx = new TransactionTemplate(transactions);
        var start = new CountDownLatch(1);
        Callable<Boolean> issue = () -> {
            start.await();
            try {
                tx.execute(status -> service.requestVerification(OWNER, ADDRESS));
                return true;
            } catch (EmailVerificationCooldownException | DataIntegrityViolationException expected) {
                return false;
            }
        };
        var pool = Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(issue);
            var b = pool.submit(issue);
            start.countDown();
            assertThat(List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("select count(*) from email_verification_challenges where owner_id = ?",
                Integer.class, OWNER)).isOne();
        verify(mail).sendEmailVerificationMail(anyLong(), eq(ADDRESS), anyString());
        verifyNoMoreInteractions(mail);
    }

    @Test
    void committedResendAndOwnerDeletionInvalidatePendingDispatchEvenWithoutSubscription() {
        var service = new EmailVerificationService(challenges, mail);
        var tx = new TransactionTemplate(transactions);
        tx.execute(status -> service.requestVerification(OWNER, ADDRESS));
        var first = latest(tx);
        assertThat(gate.verificationPending(first.getId(), ADDRESS)).isTrue();
        assertThatThrownBy(() -> tx.execute(status -> service.requestVerification(OWNER, ADDRESS)))
                .isInstanceOf(EmailVerificationCooldownException.class);
        jdbc.update("update email_verification_challenges set created_at = ? where owner_id = ?",
                LocalDateTime.now().minusSeconds(31), OWNER);
        tx.execute(status -> service.requestVerification(OWNER, ADDRESS));
        var second = latest(tx);
        assertThat(gate.verificationPending(first.getId(), ADDRESS)).isFalse();
        assertThat(gate.verificationPending(second.getId(), ADDRESS)).isTrue();
        users.deleteCurrentData(OWNER);
        assertThat(service.pendingForOwner(OWNER)).isEmpty();
        assertThat(gate.verificationPending(second.getId(), ADDRESS)).isFalse();
        verify(mail, times(2)).sendEmailVerificationMail(anyLong(), eq(ADDRESS), anyString());
    }

    @Test
    void resumeReadsOnlyAnActiveRequestForThisOwnerAndHasNoMailSideEffects() {
        var service = new EmailVerificationService(challenges, mail);
        var tx = new TransactionTemplate(transactions);
        assertThatThrownBy(() -> service.pendingForOwner(" ")).isInstanceOf(SecurityException.class);
        assertThat(service.pendingForOwner(OWNER)).isEmpty();
        tx.execute(status -> service.requestVerification(OWNER, ADDRESS));
        assertThat(service.pendingForOwner("other-local-fixture")).isEmpty();
        var pending = service.pendingForOwner(OWNER).orElseThrow();
        assertThat(pending.email()).isEqualTo(ADDRESS);
        assertThat(pending.expiresAt()).isEqualTo(latest(tx).getExpiresAt());
        jdbc.update("update email_verification_challenges set failed_attempts = 5 where owner_id = ?", OWNER);
        assertThat(service.pendingForOwner(OWNER)).isEmpty();
        jdbc.update("update email_verification_challenges set failed_attempts = 0, consumed_at = ? where owner_id = ?",
                LocalDateTime.now(), OWNER);
        assertThat(service.pendingForOwner(OWNER)).isEmpty();
        verify(mail).sendEmailVerificationMail(anyLong(), eq(ADDRESS), anyString());
        verifyNoMoreInteractions(mail);
    }

    @Test
    void rollbackDoesNotSendAndExpiredRowsAreRejectedBeforeCleanup() {
        var service = new EmailVerificationService(challenges, mail);
        var tx = new TransactionTemplate(transactions);
        tx.executeWithoutResult(status -> {
            service.requestVerification(OWNER, ADDRESS);
            status.setRollbackOnly();
        });
        verifyNoInteractions(mail);
        tx.execute(status -> service.requestVerification(OWNER, ADDRESS));
        var challenge = latest(tx);
        jdbc.update("update email_verification_challenges set expires_at = ? where owner_id = ?",
                LocalDateTime.now().minusSeconds(1), OWNER);
        assertThat(gate.verificationPending(challenge.getId(), ADDRESS)).isFalse();
        assertThat(service.pendingForOwner(OWNER)).isEmpty();
        assertThatThrownBy(() -> tx.execute(status -> service.confirmCode(OWNER, ADDRESS, "123456")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("만료");
        tx.executeWithoutResult(status -> service.removeObsoleteChallenges());
        assertThat(challenges.findById(challenge.getId())).isEmpty();
    }

    private EmailVerificationChallenge latest(TransactionTemplate tx) {
        return tx.execute(s -> challenges.findFirstByOwnerIdOrderByCreatedAtDesc(OWNER).orElseThrow());
    }
}
