package com.docconvert.repository;

import com.docconvert.entity.Webhook;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface WebhookRepository extends JpaRepository<Webhook, Long> {

    List<Webhook> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<Webhook> findByUserIdAndIsActiveTrue(Long userId);

    @Query("SELECT w FROM Webhook w WHERE w.user.id = :userId AND w.isActive = true AND :event MEMBER OF w.events")
    List<Webhook> findActiveWebhooksForEvent(@Param("userId") Long userId, @Param("event") String event);

    @Modifying
    @Query("UPDATE Webhook w SET w.lastTriggeredAt = :now, w.lastStatus = :status WHERE w.id = :id")
    void updateLastTriggered(@Param("id") Long id, @Param("now") LocalDateTime now, @Param("status") String status);

    @Modifying
    @Query("UPDATE Webhook w SET w.failureCount = w.failureCount + 1 WHERE w.id = :id")
    void incrementFailureCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Webhook w SET w.failureCount = 0 WHERE w.id = :id")
    void resetFailureCount(@Param("id") Long id);

    @Query("SELECT w FROM Webhook w WHERE w.isActive = true AND w.failureCount >= :maxFailures")
    List<Webhook> findWebhooksToDisable(@Param("maxFailures") Integer maxFailures);
}