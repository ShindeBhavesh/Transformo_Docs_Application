package com.docconvert.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "conversion_history", indexes = {
        @Index(name = "idx_conversion_user_id", columnList = "user_id"),
        @Index(name = "idx_conversion_type", columnList = "conversion_type"),
        @Index(name = "idx_conversion_status", columnList = "status"),
        @Index(name = "idx_conversion_started_at", columnList = "started_at")
})
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConversionHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_file_id")
    private UserFile sourceFile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "converted_file_id")
    private UserFile convertedFile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "preset_id")
    private ConversionPreset preset;

    @Column(name = "conversion_type", nullable = false, length = 50)
    private String conversionType;

    @Column(name = "source_format", nullable = false, length = 20)
    private String sourceFormat;

    @Column(name = "target_format", nullable = false, length = 20)
    private String targetFormat;

    @Column(name = "source_file_name", nullable = false)
    private String sourceFileName;

    @Column(name = "converted_file_name")
    private String convertedFileName;

    @Column(name = "source_file_size")
    private Long sourceFileSize;

    @Column(name = "converted_file_size")
    private Long convertedFileSize;

    @Column(name = "compression_ratio")
    private Double compressionRatio;

    @Column(name = "options_json", columnDefinition = "JSON")
    private String optionsJson;

    @Column(length = 20)
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private ConversionStatus status = ConversionStatus.PENDING;

    @Column(name = "progress")
    @Builder.Default
    private Integer progress = 0;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "error_code", length = 50)
    private String errorCode;

    @Column(name = "processing_time_ms")
    private Long processingTimeMs;

    @Column(name = "is_batch")
    @Builder.Default
    private Boolean isBatch = false;

    @Column(name = "batch_id", length = 50)
    private String batchId;

    @Column(name = "batch_index")
    private Integer batchIndex;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "ip_address", length = 50)
    private String ipAddress;

    @Column(name = "user_agent", columnDefinition = "TEXT")
    private String userAgent;

    @PrePersist
    protected void onCreate() {
        startedAt = LocalDateTime.now();
    }

    public enum ConversionStatus {
        PENDING, QUEUED, PROCESSING, COMPLETED, FAILED, CANCELLED
    }

    public void calculateCompressionRatio() {
        if (sourceFileSize != null && convertedFileSize != null && sourceFileSize > 0) {
            this.compressionRatio = 1.0 - ((double) convertedFileSize / sourceFileSize);
        }
    }
}