package com.docconvert.repository;

import com.docconvert.entity.WebhookDelivery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface WebhookDeliveryRepository extends JpaRepository<WebhookDelivery, Long> {

    Page<WebhookDelivery> findByWebhookIdOrderByCreatedAtDesc(Long webhookId, Pageable pageable);

    List<WebhookDelivery> findByWebhookIdAndStatus(Long webhookId, WebhookDelivery.DeliveryStatus status);

    @Query("SELECT d FROM WebhookDelivery d WHERE d.status = 'FAILED' AND d.attemptCount < :maxAttempts " +
            "AND d.nextRetryAt <= :now")
    List<WebhookDelivery> findDeliveriesToRetry(@Param("maxAttempts") Integer maxAttempts, @Param("now") LocalDateTime now);

    @Query("SELECT d.status, COUNT(d) FROM WebhookDelivery d WHERE d.webhook.id = :webhookId GROUP BY d.status")
    List<Object[]> countByStatus(@Param("webhookId") Long webhookId);

    long countByWebhookIdAndStatus(Long webhookId, WebhookDelivery.DeliveryStatus status);
}