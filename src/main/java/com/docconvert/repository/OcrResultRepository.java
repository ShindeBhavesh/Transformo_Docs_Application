package com.docconvert.repository;

import com.docconvert.entity.OcrResult;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface OcrResultRepository extends JpaRepository<OcrResult, Long> {

    List<OcrResult> findByUserIdOrderByCreatedAtDesc(Long userId);

    Page<OcrResult> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<OcrResult> findBySourceFileId(Long sourceFileId);

    long countByUserId(Long userId);

    @Query("SELECT AVG(o.processingTimeMs) FROM OcrResult o WHERE o.user.id = :userId")
    Double getAverageProcessingTime(@Param("userId") Long userId);

    @Query("SELECT SUM(o.wordCount) FROM OcrResult o WHERE o.user.id = :userId")
    Long getTotalWordsExtracted(@Param("userId") Long userId);

    @Query("SELECT o FROM OcrResult o WHERE o.user.id = :userId AND o.createdAt >= :startDate")
    List<OcrResult> findByUserIdAndDateRange(@Param("userId") Long userId, @Param("startDate") LocalDateTime startDate);

    @Query("SELECT o FROM OcrResult o WHERE o.user.id = :userId AND " +
            "LOWER(o.extractedText) LIKE LOWER(CONCAT('%', :query, '%'))")
    List<OcrResult> searchInExtractedText(@Param("userId") Long userId, @Param("query") String query);
}