package com.docconvert.controller;

import com.docconvert.dto.FileDTOs.ApiResponse;
import com.docconvert.dto.WebhookDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.service.UserService;
import com.docconvert.service.WebhookService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/webhooks")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "Webhooks", description = "Webhook configuration and delivery endpoints")
public class WebhookController {

    private final WebhookService webhookService;
    private final UserService userService;

    @PostMapping
    @Operation(summary = "Create webhook", description = "Creates a new webhook endpoint")
    public ResponseEntity<ApiResponse<WebhookDTO>> createWebhook(
            @RequestBody CreateWebhookRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            WebhookDTO webhook = webhookService.createWebhook(user, request);
            return ResponseEntity.ok(ApiResponse.success("Webhook created", webhook));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to create webhook: " + e.getMessage()));
        }
    }

    @GetMapping
    @Operation(summary = "Get webhooks", description = "Returns list of user's webhooks")
    public ResponseEntity<ApiResponse<List<WebhookDTO>>> getWebhooks(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<WebhookDTO> webhooks = webhookService.getWebhooks(user);
            return ResponseEntity.ok(ApiResponse.success(webhooks));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to get webhooks: " + e.getMessage()));
        }
    }

    @GetMapping("/{webhookId}")
    @Operation(summary = "Get webhook", description = "Returns details of a specific webhook")
    public ResponseEntity<ApiResponse<WebhookDTO>> getWebhook(
            @PathVariable Long webhookId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            WebhookDTO webhook = webhookService.getWebhook(webhookId, user);
            return ResponseEntity.ok(ApiResponse.success(webhook));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to get webhook: " + e.getMessage()));
        }
    }

    @PutMapping("/{webhookId}")
    @Operation(summary = "Update webhook", description = "Updates a webhook configuration")
    public ResponseEntity<ApiResponse<WebhookDTO>> updateWebhook(
            @PathVariable Long webhookId,
            @RequestBody UpdateWebhookRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            WebhookDTO webhook = webhookService.updateWebhook(webhookId, user, request);
            return ResponseEntity.ok(ApiResponse.success("Webhook updated", webhook));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to update webhook: " + e.getMessage()));
        }
    }

    @DeleteMapping("/{webhookId}")
    @Operation(summary = "Delete webhook", description = "Deletes a webhook")
    public ResponseEntity<ApiResponse<Void>> deleteWebhook(
            @PathVariable Long webhookId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            webhookService.deleteWebhook(webhookId, user);
            return ResponseEntity.ok(ApiResponse.success("Webhook deleted", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to delete webhook: " + e.getMessage()));
        }
    }

    @PostMapping("/{webhookId}/test")
    @Operation(summary = "Test webhook", description = "Sends a test payload to the webhook")
    public ResponseEntity<ApiResponse<Void>> testWebhook(
            @PathVariable Long webhookId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            webhookService.testWebhook(webhookId, user);
            return ResponseEntity.ok(ApiResponse.success("Test webhook sent", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Test failed: " + e.getMessage()));
        }
    }

    @GetMapping("/{webhookId}/deliveries")
    @Operation(summary = "Get deliveries", description = "Returns delivery history for a webhook")
    public ResponseEntity<ApiResponse<List<WebhookDeliveryDTO>>> getDeliveries(
            @PathVariable Long webhookId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<WebhookDeliveryDTO> deliveries = webhookService.getDeliveries(webhookId, user, page, size);
            return ResponseEntity.ok(ApiResponse.success(deliveries));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to get deliveries: " + e.getMessage()));
        }
    }

    @PostMapping("/deliveries/{deliveryId}/retry")
    @Operation(summary = "Retry delivery", description = "Retries a failed webhook delivery")
    public ResponseEntity<ApiResponse<Void>> retryDelivery(
            @PathVariable Long deliveryId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            webhookService.retryDelivery(deliveryId, user);
            return ResponseEntity.ok(ApiResponse.success("Delivery retried", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Retry failed: " + e.getMessage()));
        }
    }
}