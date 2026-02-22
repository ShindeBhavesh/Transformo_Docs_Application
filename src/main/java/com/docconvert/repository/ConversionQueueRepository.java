package com.docconvert.repository;

import com.docconvert.entity.ConversionQueue;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ConversionQueueRepository extends JpaRepository<ConversionQueue, Long> {

    List<ConversionQueue> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<ConversionQueue> findByUserIdAndStatus(Long userId, ConversionQueue.QueueStatus status);

    List<ConversionQueue> findByBatchIdOrderByCreatedAtAsc(String batchId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT q FROM ConversionQueue q WHERE q.status = 'PENDING' AND q.scheduledAt <= :now " +
            "ORDER BY q.priority DESC, q.createdAt ASC")
    List<ConversionQueue> findPendingTasksForProcessing(@Param("now") LocalDateTime now, Pageable pageable);

    @Query("SELECT q FROM ConversionQueue q WHERE q.status = 'SCHEDULED' AND q.scheduledAt <= :now")
    List<ConversionQueue> findScheduledTasksDue(@Param("now") LocalDateTime now);

    @Query("SELECT q FROM ConversionQueue q WHERE q.status = 'FAILED' AND q.retryCount < q.maxRetries")
    List<ConversionQueue> findTasksToRetry();

    @Modifying
    @Query("UPDATE ConversionQueue q SET q.status = :status, q.startedAt = :startedAt WHERE q.id = :id")
    void updateStatusToProcessing(@Param("id") Long id, @Param("status") ConversionQueue.QueueStatus status,
                                  @Param("startedAt") LocalDateTime startedAt);

    @Modifying
    @Query("UPDATE ConversionQueue q SET q.status = :status, q.completedAt = :completedAt WHERE q.id = :id")
    void updateStatusToCompleted(@Param("id") Long id, @Param("status") ConversionQueue.QueueStatus status,
                                 @Param("completedAt") LocalDateTime completedAt);

    @Modifying
    @Query("UPDATE ConversionQueue q SET q.status = 'FAILED', q.errorMessage = :error, " +
            "q.retryCount = q.retryCount + 1 WHERE q.id = :id")
    void updateStatusToFailed(@Param("id") Long id, @Param("error") String error);

    long countByUserIdAndStatus(Long userId, ConversionQueue.QueueStatus status);

    @Query("SELECT COUNT(q) FROM ConversionQueue q WHERE q.status IN ('PENDING', 'SCHEDULED', 'PROCESSING')")
    long countActiveQueueItems();
}