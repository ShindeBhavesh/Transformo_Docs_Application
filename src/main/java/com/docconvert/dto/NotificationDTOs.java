package com.docconvert.dto;

import lombok.*;
import java.util.List;

public class NotificationDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class NotificationDTO {
        private Long id;
        private String type;
        private String title;
        private String message;
        private String icon;
        private String color;
        private String actionUrl;
        private String actionText;
        private Boolean isRead;
        private String readAt;
        private String createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class NotificationListResponse {
        private List<NotificationDTO> notifications;
        private Long unreadCount;
        private Long totalCount;
        private Integer currentPage;
        private Integer totalPages;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class MarkReadRequest {
        private List<Long> notificationIds;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class NotificationPreferences {
        private Boolean emailOnConversionComplete;
        private Boolean emailOnShareAccess;
        private Boolean emailOnStorageWarning;
        private Boolean emailOnSecurityAlert;
        private Boolean pushEnabled;
        private Boolean digestEnabled;
        private String digestFrequency; // daily, weekly
    }

    // Notification types
    public static class NotificationTypes {
        public static final String CONVERSION_COMPLETE = "conversion_complete";
        public static final String CONVERSION_FAILED = "conversion_failed";
        public static final String FILE_SHARED = "file_shared";
        public static final String SHARE_ACCESSED = "share_accessed";
        public static final String STORAGE_WARNING = "storage_warning";
        public static final String STORAGE_FULL = "storage_full";
        public static final String SECURITY_ALERT = "security_alert";
        public static final String NEW_LOGIN = "new_login";
        public static final String PASSWORD_CHANGED = "password_changed";
        public static final String TEAM_INVITE = "team_invite";
        public static final String BATCH_COMPLETE = "batch_complete";
        public static final String SCHEDULED_TASK = "scheduled_task";
        public static final String SYSTEM = "system";
    }
}