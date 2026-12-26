package com.example.WebSideProject.service;

import com.example.WebSideProject.Enum.WeatherPeriod;
import com.example.WebSideProject.entity.User;
import com.example.WebSideProject.repository.UserRepository;
import com.example.WebSideProject.repository.EmailVerificationChallengeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/** Short transaction after message preparation. Never hold a DB lock across an SMTP call. */
@Service
@RequiredArgsConstructor
public class MailDispatchGate {
    public static final int RECOVERY_MINUTES = 5;
    private final UserRepository users;
    private final EmailVerificationChallengeRepository challenges;
    private final WeatherMailHistoryService history;

    @Transactional(readOnly = true, propagation = Propagation.REQUIRES_NEW)
    public boolean verificationPending(Long id, String email) {
        return id != null && challenges.existsByIdAndEmailAndVerifiedAtIsNullAndConsumedAtIsNullAndExpiresAtAfter(
                id, email, LocalDateTime.now());
    }

    /** Only used for legacy rows without an unsubscribe link. Return the committed
     * value to the renderer. A token generated during read-only hydration is unsafe. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public User repairUnsubscribeLink(User snapshot) {
        User current = users.lockById(snapshot.getId()).orElse(null);
        if (!sameSubscription(current, snapshot)) return null;
        current.ensureUnsubscribeToken();
        return current;
    }

    private static boolean sameSubscription(User current, User snapshot) {
        return current != null && current.isSubscribed() && !current.isPaused()
                && Objects.equals(current.getEmail(), snapshot.getEmail())
                && Objects.equals(current.getLocationName(), snapshot.getLocationName())
                && current.getNx() == snapshot.getNx() && current.getNy() == snapshot.getNy()
                && Objects.equals(millis(current.getDeliveryChangedAt()), millis(snapshot.getDeliveryChangedAt()));
    }

    public record Slot(WeatherPeriod period, LocalDateTime scheduledAt, String fingerprint) {
        public static Slot welcome() { return new Slot(null, null, null); }
        public static Slot scheduled(WeatherPeriod period, LocalDateTime scheduledAt) {
            return new Slot(period, scheduledAt, null);
        }
        public static Slot alert(String fingerprint) { return new Slot(null, null, fingerprint); }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean claim(User snapshot, Slot slot) {
        return process(snapshot, slot, false);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void closeExpired(User snapshot, Slot slot) {
        if (slot.scheduledAt() != null) process(snapshot, slot, true);
    }

    public static boolean expiredAt(LocalDateTime due, LocalDateTime now) {
        return !now.isBefore(due.plusMinutes(RECOVERY_MINUTES + 1));
    }

    private boolean process(User snapshot, Slot slot, boolean closeOnly) {
        User current = users.lockById(snapshot.getId()).orElse(null);
        if (!sameSubscription(current, snapshot)
                || !Objects.equals(current.getUnsubscribeToken(), snapshot.getUnsubscribeToken())) return false;
        if (slot.fingerprint() != null) {
            if (!current.isSmartAlertEnabled() || current.hasReceivedSmartAlert(slot.fingerprint())
                    || current.isRainAlertEnabled() != snapshot.isRainAlertEnabled()
                    || current.isTemperatureAlertEnabled() != snapshot.isTemperatureAlertEnabled()
                    || current.isAirQualityAlertEnabled() != snapshot.isAirQualityAlertEnabled()
                    || current.isWindAlertEnabled() != snapshot.isWindAlertEnabled()) return false;
            current.markSmartAlertSent(slot.fingerprint());
        } else if (slot.scheduledAt() != null) {
            LocalDateTime due = slot.scheduledAt();
            LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Seoul"));
            if (due.isAfter(now) || !current.getNotificationTime(slot.period()).equals(due.toLocalTime())
                    || !eligibleSince(current, due)) return false;
            boolean expired = expiredAt(due, now);
            if (closeOnly && !expired) return false;
            if (!current.claimScheduledMail(slot.period(), due.toLocalDate())) return false;
            if (expired) history.recordExpiredSlot(current, slot.period());
            return !expired;
        } else if (slot.period() != null) {
            return current.isEnabledFor(slot.period());
        }
        return true;
    }

    public static boolean eligibleSince(User user, LocalDateTime due) {
        LocalDateTime changed = user.getDeliveryChangedAt() == null ? user.getCreatedAt() : user.getDeliveryChangedAt();
        return changed == null || !changed.isAfter(due);
    }

    private static LocalDateTime millis(LocalDateTime value) {
        return value == null ? null : value.truncatedTo(ChronoUnit.MILLIS);
    }
}
