package com.docconvert.service;

import com.docconvert.dto.WebhookDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.entity.Webhook;
import com.docconvert.entity.WebhookDelivery;
import com.docconvert.repository.WebhookDeliveryRepository;
import com.docconvert.repository.WebhookRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.HmacUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class WebhookService {

    private final WebhookRepository webhookRepository;
    private final WebhookDeliveryRepository deliveryRepository;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate;

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int MAX_FAILURES_BEFORE_DISABLE = 10;

    // ==================== WEBHOOK MANAGEMENT ====================

    @Transactional
    public WebhookDTO createWebhook(User user, CreateWebhookRequest request) {
        Webhook webhook = Webhook.builder()
                .user(user)
                .name(request.getName())
                .url(request.getUrl())
                .secret(request.getSecret())
                .events(request.getEvents() != null ? request.getEvents() : new HashSet<>())
                .isActive(true)
                .retryCount(request.getRetryCount() != null ? request.getRetryCount() : 3)
                .timeoutSeconds(request.getTimeoutSeconds() != null ? request.getTimeoutSeconds() : 30)
                .failureCount(0)
                .build();

        webhook = webhookRepository.save(webhook);
        return mapToDTO(webhook);
    }

    public List<WebhookDTO> getWebhooks(User user) {
        return webhookRepository.findByUserIdOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    public WebhookDTO getWebhook(Long webhookId, User user) {
        Webhook webhook = webhookRepository.findById(webhookId)
                .orElseThrow(() -> new RuntimeException("Webhook not found"));

        if (!webhook.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        return mapToDTO(webhook);
    }

    @Transactional
    public WebhookDTO updateWebhook(Long webhookId, User user, UpdateWebhookRequest request) {
        Webhook webhook = webhookRepository.findById(webhookId)
                .orElseThrow(() -> new RuntimeException("Webhook not found"));

        if (!webhook.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        if (request.getName() != null) webhook.setName(request.getName());
        if (request.getUrl() != null) webhook.setUrl(request.getUrl());
        if (request.getSecret() != null) webhook.setSecret(request.getSecret());
        if (request.getEvents() != null) webhook.setEvents(request.getEvents());
        if (request.getIsActive() != null) webhook.setIsActive(request.getIsActive());
        if (request.getRetryCount() != null) webhook.setRetryCount(request.getRetryCount());
        if (request.getTimeoutSeconds() != null) webhook.setTimeoutSeconds(request.getTimeoutSeconds());

        webhook = webhookRepository.save(webhook);
        return mapToDTO(webhook);
    }

    @Transactional
    public void deleteWebhook(Long webhookId, User user) {
        Webhook webhook = webhookRepository.findById(webhookId)
                .orElseThrow(() -> new RuntimeException("Webhook not found"));

        if (!webhook.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        webhookRepository.delete(webhook);
    }

    @Transactional
    public void testWebhook(Long webhookId, User user) {
        Webhook webhook = webhookRepository.findById(webhookId)
                .orElseThrow(() -> new RuntimeException("Webhook not found"));

        if (!webhook.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        Map<String, Object> testPayload = Map.of(
                "event", "webhook.test",
                "timestamp", LocalDateTime.now().toString(),
                "message", "This is a test webhook delivery"
        );

        deliverWebhook(webhook, "webhook.test", testPayload);
    }

    // ==================== WEBHOOK DELIVERY ====================

    @Async("webhookExecutor")
    public void triggerWebhook(User user, String event, Map<String, Object> data) {
        List<Webhook> webhooks = webhookRepository.findActiveWebhooksForEvent(user.getId(), event);

        for (Webhook webhook : webhooks) {
            deliverWebhook(webhook, event, data);
        }
    }

    @Transactional
    public void deliverWebhook(Webhook webhook, String event, Map<String, Object> data) {
        WebhookDelivery delivery = WebhookDelivery.builder()
                .webhook(webhook)
                .event(event)
                .status(WebhookDelivery.DeliveryStatus.PENDING)
                .attemptCount(0)
                .build();

        try {
            WebhookEventPayload payload = WebhookEventPayload.builder()
                    .event(event)
                    .timestamp(LocalDateTime.now().toString())
                    .userId(webhook.getUser().getId())
                    .data(data)
                    .build();

            String payloadJson = objectMapper.writeValueAsString(payload);
            delivery.setPayload(payloadJson);

            // Calculate signature if secret is set
            String signature = null;
            if (webhook.getSecret() != null && !webhook.getSecret().isEmpty()) {
                signature = "sha256=" + HmacUtils.hmacSha256Hex(webhook.getSecret(), payloadJson);
                payload = WebhookEventPayload.builder()
                        .event(event)
                        .timestamp(payload.getTimestamp())
                        .userId(payload.getUserId())
                        .data(data)
                        .signature(signature)
                        .build();
                payloadJson = objectMapper.writeValueAsString(payload);
            }

            delivery = deliveryRepository.save(delivery);

            // Make HTTP request
            long startTime = System.currentTimeMillis();

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("User-Agent", "DocConvert-Webhook/1.0");
            headers.set("X-Webhook-Event", event);
            headers.set("X-Webhook-Delivery", delivery.getId().toString());
            if (signature != null) {
                headers.set("X-Webhook-Signature", signature);
            }

            HttpEntity<String> request = new HttpEntity<>(payloadJson, headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    webhook.getUrl(),
                    HttpMethod.POST,
                    request,
                    String.class
            );

            long responseTime = System.currentTimeMillis() - startTime;

            delivery.setResponseStatus(response.getStatusCode().value());
            delivery.setResponseBody(response.getBody());
            delivery.setResponseTimeMs(responseTime);
            delivery.setAttemptCount(delivery.getAttemptCount() + 1);
            delivery.setDeliveredAt(LocalDateTime.now());

            if (response.getStatusCode().is2xxSuccessful()) {
                delivery.setStatus(WebhookDelivery.DeliveryStatus.SUCCESS);
                webhookRepository.resetFailureCount(webhook.getId());
            } else {
                delivery.setStatus(WebhookDelivery.DeliveryStatus.FAILED);
                delivery.setErrorMessage("HTTP " + response.getStatusCode().value());
                webhookRepository.incrementFailureCount(webhook.getId());
            }

            webhookRepository.updateLastTriggered(webhook.getId(), LocalDateTime.now(),
                    delivery.getStatus().name());

        } catch (Exception e) {
            log.error("Webhook delivery failed for webhook {}: {}", webhook.getId(), e.getMessage());

            delivery.setStatus(WebhookDelivery.DeliveryStatus.FAILED);
            delivery.setErrorMessage(e.getMessage());
            delivery.setAttemptCount(delivery.getAttemptCount() + 1);

            webhookRepository.incrementFailureCount(webhook.getId());
            webhookRepository.updateLastTriggered(webhook.getId(), LocalDateTime.now(), "FAILED");

            // Schedule retry if needed
            if (delivery.getAttemptCount() < webhook.getRetryCount()) {
                delivery.setStatus(WebhookDelivery.DeliveryStatus.RETRYING);
                delivery.setNextRetryAt(LocalDateTime.now().plusMinutes(
                        (long) Math.pow(2, delivery.getAttemptCount()))); // Exponential backoff
            }
        }

        deliveryRepository.save(delivery);

        // Check if webhook should be disabled
        if (webhook.getFailureCount() >= MAX_FAILURES_BEFORE_DISABLE) {
            webhook.setIsActive(false);
            webhookRepository.save(webhook);
            log.warn("Webhook {} disabled due to {} consecutive failures", webhook.getId(), webhook.getFailureCount());
        }
    }

    // ==================== DELIVERY HISTORY ====================

    public List<WebhookDeliveryDTO> getDeliveries(Long webhookId, User user, int page, int size) {
        Webhook webhook = webhookRepository.findById(webhookId)
                .orElseThrow(() -> new RuntimeException("Webhook not found"));

        if (!webhook.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        Page<WebhookDelivery> deliveries = deliveryRepository.findByWebhookIdOrderByCreatedAtDesc(
                webhookId, PageRequest.of(page, size));

        return deliveries.getContent().stream()
                .map(this::mapToDeliveryDTO)
                .collect(Collectors.toList());
    }

    @Transactional
    public void retryDelivery(Long deliveryId, User user) {
        WebhookDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new RuntimeException("Delivery not found"));

        if (!delivery.getWebhook().getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        if (delivery.getStatus() != WebhookDelivery.DeliveryStatus.FAILED) {
            throw new RuntimeException("Only failed deliveries can be retried");
        }

        // Re-deliver
        try {
            Map<String, Object> data = objectMapper.readValue(delivery.getPayload(), Map.class);
            deliverWebhook(delivery.getWebhook(), delivery.getEvent(),
                    (Map<String, Object>) data.get("data"));
        } catch (Exception e) {
            throw new RuntimeException("Failed to retry delivery: " + e.getMessage());
        }
    }

    // ==================== HELPER METHODS ====================

    private WebhookDTO mapToDTO(Webhook webhook) {
        return WebhookDTO.builder()
                .id(webhook.getId())
                .name(webhook.getName())
                .url(webhook.getUrl())
                .events(webhook.getEvents())
                .isActive(webhook.getIsActive())
                .retryCount(webhook.getRetryCount())
                .timeoutSeconds(webhook.getTimeoutSeconds())
                .lastTriggeredAt(webhook.getLastTriggeredAt() != null ?
                        webhook.getLastTriggeredAt().format(FORMATTER) : null)
                .lastStatus(webhook.getLastStatus())
                .failureCount(webhook.getFailureCount())
                .createdAt(webhook.getCreatedAt().format(FORMATTER))
                .build();
    }

    private WebhookDeliveryDTO mapToDeliveryDTO(WebhookDelivery delivery) {
        return WebhookDeliveryDTO.builder()
                .id(delivery.getId())
                .event(delivery.getEvent())
                .responseStatus(delivery.getResponseStatus())
                .responseTimeMs(delivery.getResponseTimeMs())
                .status(delivery.getStatus().name())
                .attemptCount(delivery.getAttemptCount())
                .createdAt(delivery.getCreatedAt().format(FORMATTER))
                .deliveredAt(delivery.getDeliveredAt() != null ?
                        delivery.getDeliveredAt().format(FORMATTER) : null)
                .errorMessage(delivery.getErrorMessage())
                .build();
    }
}