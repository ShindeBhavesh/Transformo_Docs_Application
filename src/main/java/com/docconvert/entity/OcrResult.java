package com.docconvert.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "ocr_results")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OcrResult {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_file_id")
    private UserFile sourceFile;

    @Column(name = "extracted_text", columnDefinition = "LONGTEXT")
    private String extractedText;

    @Column(columnDefinition = "DOUBLE")
    private Double confidence;

    @Column(length = 20)
    @Builder.Default
    private String language = "eng";

    @Column(name = "detected_languages", length = 100)
    private String detectedLanguages;

    @Column(name = "word_count")
    private Integer wordCount;

    @Column(name = "character_count")
    private Integer characterCount;

    @Column(name = "page_count")
    private Integer pageCount;

    @Column(name = "processing_time_ms")
    private Long processingTimeMs;

    @Column(name = "engine_version", length = 50)
    private String engineVersion;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        if (extractedText != null) {
            wordCount = extractedText.split("\\s+").length;
            characterCount = extractedText.length();
        }
    }
}