package com.example.WebSideProject.repository;

import com.example.WebSideProject.entity.EmailVerificationChallenge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

import java.time.LocalDateTime;
import java.util.Optional;

public interface EmailVerificationChallengeRepository extends JpaRepository<EmailVerificationChallenge, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailVerificationChallenge> findByTokenHash(String tokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailVerificationChallenge> findFirstByOwnerIdAndEmailOrderByCreatedAtDesc(
            String ownerId,
            String email
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<EmailVerificationChallenge> findFirstByOwnerIdOrderByCreatedAtDesc(String ownerId);

    Optional<EmailVerificationChallenge> findByActiveOwnerAndConsumedAtIsNullAndExpiresAtAfter(
            String activeOwner, LocalDateTime now);

    @Modifying
    @Query("delete from EmailVerificationChallenge c where c.ownerId = :ownerId")
    int deleteAllForOwner(@Param("ownerId") String ownerId);

    @Modifying
    @Query("delete from EmailVerificationChallenge c where c.expiresAt <= :now " +
           "or (c.consumedAt is not null and c.createdAt <= :cutoff)")
    int deleteObsolete(@Param("now") LocalDateTime now, @Param("cutoff") LocalDateTime cutoff);

    boolean existsByIdAndEmailAndVerifiedAtIsNullAndConsumedAtIsNullAndExpiresAtAfter(
            Long id, String email, LocalDateTime now);
}
