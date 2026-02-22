package com.docconvert.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "conversion_queue", indexes = {
        @Index(name = "idx_queue_status", columnList = "status"),
        @Index(name = "idx_queue_priority", columnList = "priority"),
        @Index(name = "idx_queue_scheduled_at", columnList = "scheduled_at")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConversionQueue {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_file_id", nullable = false)
    private UserFile sourceFile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "preset_id")
    private ConversionPreset preset;

    @Column(name = "conversion_type", nullable = false, length = 50)
    private String conversionType;

    @Column(name = "options_json", columnDefinition = "JSON")
    private String optionsJson;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20)
    @Builder.Default
    private QueueStatus status = QueueStatus.PENDING;

    @Column(name = "priority")
    @Builder.Default
    private Integer priority = 5;

    @Column(name = "retry_count")
    @Builder.Default
    private Integer retryCount = 0;

    @Column(name = "max_retries")
    @Builder.Default
    private Integer maxRetries = 3;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "batch_id", length = 50)
    private String batchId;

    @Column(name = "scheduled_at")
    private LocalDateTime scheduledAt;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "webhook_url", length = 500)
    private String webhookUrl;

    @Column(name = "callback_data", columnDefinition = "JSON")
    private String callbackData;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (scheduledAt == null) {
            scheduledAt = LocalDateTime.now();
        }
    }

    public enum QueueStatus {
        PENDING, SCHEDULED, PROCESSING, COMPLETED, FAILED, CANCELLED
    }
}