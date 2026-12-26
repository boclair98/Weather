package com.example.WebSideProject.repository;

import com.example.WebSideProject.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.domain.Pageable;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> lockById(@Param("id") Long id);

    String OWNED = "(u.ownerId = :owner or ((u.ownerId is null or trim(u.ownerId) = '') and u.codersUserId = :owner))";

    @Query("select u from User u where " + OWNED +
            " order by case when u.subscribed = true then 0 when u.paused = true and u.unsubscribedAt is null then 1 else 2 end, u.id")
    List<User> findOwnedForManagement(@Param("owner") String owner, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where " + OWNED + " order by u.id")
    List<User> lockAllOwned(@Param("owner") String owner);

    @Query("select u from User u where u.subscribed = true and u.id > :after " +
           "and (:alertsOnly = false or u.smartAlertEnabled = true) order by u.id")
    List<User> activePage(@Param("after") long after, @Param("alertsOnly") boolean alertsOnly, Pageable page);
    Optional<User> findByEmail(String email);
    Optional<User> findByCodersUserId(String codersUserId);
    Optional<User> findByUnsubscribeToken(String unsubscribeToken);
    boolean existsByEmail(String email);

    @Query("select u from User u where u.subscribed = true and u.morningEnabled = true " +
            "and u.morningTime between :start and :end and u.id > :after " +
            "and (u.lastMorningMailDate is null or u.lastMorningMailDate < :date) order by u.id")
    List<User> findDueMorningSubscribers(@Param("start") LocalTime start, @Param("end") LocalTime end,
            @Param("date") LocalDate date, @Param("after") long after, Pageable page);

    @Query("select u from User u where u.subscribed = true and u.afternoonEnabled = true " +
            "and u.afternoonTime between :start and :end and u.id > :after " +
            "and (u.lastAfternoonMailDate is null or u.lastAfternoonMailDate < :date) order by u.id")
    List<User> findDueAfternoonSubscribers(@Param("start") LocalTime start, @Param("end") LocalTime end,
            @Param("date") LocalDate date, @Param("after") long after, Pageable page);

    @Query("select u from User u where u.subscribed = true and u.eveningEnabled = true " +
            "and u.eveningTime between :start and :end and u.id > :after " +
            "and (u.lastEveningMailDate is null or u.lastEveningMailDate < :date) order by u.id")
    List<User> findDueEveningSubscribers(@Param("start") LocalTime start, @Param("end") LocalTime end,
            @Param("date") LocalDate date, @Param("after") long after, Pageable page);

    @Modifying
    @Query(value = "DELETE FROM weather_mail_histories WHERE user_email = :email", nativeQuery = true)
    int deleteMailHistoriesByEmail(@Param("email") String email);
}
