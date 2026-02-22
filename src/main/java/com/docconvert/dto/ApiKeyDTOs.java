package com.docconvert.dto;

import lombok.*;
import java.util.Set;

public class ApiKeyDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ApiKeyDTO {
        private Long id;
        private String name;
        private String keyPrefix;
        private String description;
        private Set<String> scopes;
        private Integer rateLimit;
        private Integer rateLimitWindow;
        private Boolean isActive;
        private String expiresAt;
        private String lastUsedAt;
        private String lastUsedIp;
        private Long usageCount;
        private String createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CreateApiKeyRequest {
        private String name;
        private String description;
        private Set<String> scopes;
        private Integer rateLimit;
        private Integer expirationDays;
        private String allowedIps;
        private String allowedDomains;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CreateApiKeyResponse {
        private Long id;
        private String name;
        private String apiKey; // Only shown once
        private String keyPrefix;
        private Set<String> scopes;
        private String expiresAt;
        private String createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UpdateApiKeyRequest {
        private String name;
        private String description;
        private Set<String> scopes;
        private Integer rateLimit;
        private Boolean isActive;
        private String allowedIps;
        private String allowedDomains;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ApiKeyUsageDTO {
        private Long totalRequests;
        private Long requestsToday;
        private Long requestsThisHour;
        private java.util.Map<String, Long> requestsByEndpoint;
        private java.util.List<ApiKeyUsageEntry> recentUsage;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ApiKeyUsageEntry {
        private String endpoint;
        private String method;
        private Integer responseStatus;
        private Long responseTime;
        private String ipAddress;
        private String timestamp;
    }

    // Available API scopes
    public static class ApiScopes {
        public static final String FILES_READ = "files:read";
        public static final String FILES_WRITE = "files:write";
        public static final String FILES_DELETE = "files:delete";
        public static final String CONVERT = "convert";
        public static final String OCR = "ocr";
        public static final String SHARE = "share";
        public static final String METADATA = "metadata";
        public static final String BATCH = "batch";
        public static final String ADMIN = "admin";
    }
}