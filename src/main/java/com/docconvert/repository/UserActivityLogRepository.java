package com.docconvert.repository;

import com.docconvert.entity.UserActivityLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface UserActivityLogRepository extends JpaRepository<UserActivityLog, Long> {

    List<UserActivityLog> findByUserIdOrderByCreatedAtDesc(Long userId);

    Page<UserActivityLog> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    List<UserActivityLog> findByUserIdAndActivityType(Long userId, String activityType);

    @Query("SELECT a FROM UserActivityLog a WHERE a.user.id = :userId AND a.createdAt >= :startDate ORDER BY a.createdAt DESC")
    List<UserActivityLog> findRecentActivity(@Param("userId") Long userId, @Param("startDate") LocalDateTime startDate);

    @Query("SELECT a.activityType, COUNT(a) FROM UserActivityLog a WHERE a.user.id = :userId GROUP BY a.activityType")
    List<Object[]> countByActivityType(@Param("userId") Long userId);

    @Query("SELECT DATE(a.createdAt), COUNT(a) FROM UserActivityLog a WHERE a.user.id = :userId " +
            "AND a.createdAt >= :startDate GROUP BY DATE(a.createdAt) ORDER BY DATE(a.createdAt)")
    List<Object[]> getDailyActivityCounts(@Param("userId") Long userId, @Param("startDate") LocalDateTime startDate);

    @Query("SELECT a FROM UserActivityLog a WHERE a.user.id = :userId AND " +
            "(a.activityType = :type OR :type IS NULL) AND a.createdAt BETWEEN :startDate AND :endDate")
    Page<UserActivityLog> findByFilters(@Param("userId") Long userId, @Param("type") String type,
                                        @Param("startDate") LocalDateTime startDate,
                                        @Param("endDate") LocalDateTime endDate, Pageable pageable);
}