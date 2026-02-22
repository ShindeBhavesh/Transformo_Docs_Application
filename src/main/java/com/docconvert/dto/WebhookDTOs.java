package com.docconvert.dto;

import lombok.*;
import java.util.List;
import java.util.Set;

public class WebhookDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class WebhookDTO {
        private Long id;
        private String name;
        private String url;
        private Set<String> events;
        private Boolean isActive;
        private Integer retryCount;
        private Integer timeoutSeconds;
        private String lastTriggeredAt;
        private String lastStatus;
        private Integer failureCount;
        private String createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateWebhookRequest {
        private String name;
        private String url;
        private String secret;
        private Set<String> events;
        private Integer retryCount;
        private Integer timeoutSeconds;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateWebhookRequest {
        private String name;
        private String url;
        private String secret;
        private Set<String> events;
        private Boolean isActive;
        private Integer retryCount;
        private Integer timeoutSeconds;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class WebhookDeliveryDTO {
        private Long id;
        private String event;
        private Integer responseStatus;
        private Long responseTimeMs;
        private String status;
        private Integer attemptCount;
        private String createdAt;
        private String deliveredAt;
        private String errorMessage;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class WebhookEventPayload {
        private String event;
        private String timestamp;
        private Long userId;
        private Object data;
        private String signature;
    }

    // Available webhook events
    public static class WebhookEvents {
        public static final String FILE_UPLOADED = "file.uploaded";
        public static final String FILE_DELETED = "file.deleted";
        public static final String FILE_SHARED = "file.shared";
        public static final String CONVERSION_STARTED = "conversion.started";
        public static final String CONVERSION_COMPLETED = "conversion.completed";
        public static final String CONVERSION_FAILED = "conversion.failed";
        public static final String OCR_COMPLETED = "ocr.completed";
        public static final String BATCH_COMPLETED = "batch.completed";
        public static final String STORAGE_LIMIT_WARNING = "storage.limit_warning";
        public static final String SHARE_ACCESSED = "share.accessed";
        public static final String SHARE_DOWNLOADED = "share.downloaded";
    }
}