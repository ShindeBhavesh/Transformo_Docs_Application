package com.docconvert.repository;

import com.docconvert.entity.ConversionHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ConversionHistoryRepository extends JpaRepository<ConversionHistory, Long> {

    List<ConversionHistory> findByUserIdOrderByStartedAtDesc(Long userId);

    Page<ConversionHistory> findByUserIdOrderByStartedAtDesc(Long userId, Pageable pageable);

    List<ConversionHistory> findByUserIdAndStatus(Long userId, ConversionHistory.ConversionStatus status);

    List<ConversionHistory> findByBatchIdOrderByBatchIndexAsc(String batchId);

    long countByUserId(Long userId);

    long countByUserIdAndStatus(Long userId, ConversionHistory.ConversionStatus status);

    @Query("SELECT COUNT(c) FROM ConversionHistory c WHERE c.user.id = :userId AND c.conversionType = :type")
    long countByUserIdAndConversionType(@Param("userId") Long userId, @Param("type") String type);

    @Query("SELECT c.conversionType, COUNT(c) FROM ConversionHistory c WHERE c.user.id = :userId GROUP BY c.conversionType")
    List<Object[]> countByConversionType(@Param("userId") Long userId);

    @Query("SELECT c.status, COUNT(c) FROM ConversionHistory c WHERE c.user.id = :userId GROUP BY c.status")
    List<Object[]> countByStatus(@Param("userId") Long userId);

    @Query("SELECT AVG(c.processingTimeMs) FROM ConversionHistory c WHERE c.user.id = :userId AND c.status = 'COMPLETED'")
    Double getAverageProcessingTime(@Param("userId") Long userId);

    @Query("SELECT DATE(c.startedAt), COUNT(c) FROM ConversionHistory c " +
            "WHERE c.user.id = :userId AND c.startedAt >= :startDate GROUP BY DATE(c.startedAt) ORDER BY DATE(c.startedAt)")
    List<Object[]> getDailyConversionCounts(@Param("userId") Long userId, @Param("startDate") LocalDateTime startDate);

    @Modifying
    @Query("DELETE FROM ConversionHistory ch WHERE ch.user.id = :userId")
    void deleteByUserId(@Param("userId") Long userId);

    @Modifying
    @Query("UPDATE ConversionHistory c SET c.status = :status, c.errorMessage = :errorMessage, " +
            "c.completedAt = :completedAt WHERE c.id = :id")
    void updateStatus(@Param("id") Long id, @Param("status") ConversionHistory.ConversionStatus status,
                      @Param("errorMessage") String errorMessage, @Param("completedAt") LocalDateTime completedAt);

    @Query("SELECT c FROM ConversionHistory c WHERE c.user.id = :userId AND c.startedAt >= :startDate AND c.startedAt <= :endDate")
    List<ConversionHistory> findByUserIdAndDateRange(@Param("userId") Long userId,
                                                     @Param("startDate") LocalDateTime startDate,
                                                     @Param("endDate") LocalDateTime endDate);
}