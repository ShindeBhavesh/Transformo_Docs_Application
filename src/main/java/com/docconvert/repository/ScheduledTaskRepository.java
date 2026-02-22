package com.docconvert.repository;

import com.docconvert.entity.ScheduledTask;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ScheduledTaskRepository extends JpaRepository<ScheduledTask, Long> {

    List<ScheduledTask> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<ScheduledTask> findByUserIdAndStatus(Long userId, ScheduledTask.TaskStatus status);

    @Query("SELECT t FROM ScheduledTask t WHERE t.status = 'ACTIVE' AND t.nextRunAt <= :now")
    List<ScheduledTask> findTasksDue(@Param("now") LocalDateTime now);

    @Query("SELECT t FROM ScheduledTask t WHERE t.status = 'ACTIVE' AND t.isRecurring = true")
    List<ScheduledTask> findRecurringTasks();

    @Modifying
    @Query("UPDATE ScheduledTask t SET t.lastRunAt = :now, t.runCount = t.runCount + 1, " +
            "t.nextRunAt = :nextRun WHERE t.id = :id")
    void updateAfterRun(@Param("id") Long id, @Param("now") LocalDateTime now, @Param("nextRun") LocalDateTime nextRun);

    @Modifying
    @Query("UPDATE ScheduledTask t SET t.status = :status, t.lastError = :error, " +
            "t.failureCount = t.failureCount + 1 WHERE t.id = :id")
    void updateOnFailure(@Param("id") Long id, @Param("status") ScheduledTask.TaskStatus status, @Param("error") String error);
}