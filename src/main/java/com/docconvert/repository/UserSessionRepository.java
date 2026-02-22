package com.docconvert.repository;

import com.docconvert.entity.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserSessionRepository extends JpaRepository<UserSession, Long> {

    List<UserSession> findByUserIdAndIsActiveTrueOrderByLastActivityAtDesc(Long userId);

    Optional<UserSession> findBySessionToken(String sessionToken);

    Optional<UserSession> findByRefreshToken(String refreshToken);

    @Query("SELECT s FROM UserSession s WHERE s.user.id = :userId AND s.isActive = true AND s.isCurrent = true")
    Optional<UserSession> findCurrentSession(@Param("userId") Long userId);

    @Query("SELECT s FROM UserSession s WHERE s.isActive = true AND s.expiresAt < :now")
    List<UserSession> findExpiredSessions(@Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE UserSession s SET s.lastActivityAt = :now WHERE s.sessionToken = :token")
    void updateLastActivity(@Param("token") String token, @Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE UserSession s SET s.isActive = false, s.revokedAt = :now WHERE s.id = :id")
    void revokeSession(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE UserSession s SET s.isActive = false, s.revokedAt = :now WHERE s.user.id = :userId AND s.id != :currentSessionId")
    void revokeOtherSessions(@Param("userId") Long userId, @Param("currentSessionId") Long currentSessionId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE UserSession s SET s.isActive = false, s.revokedAt = :now WHERE s.user.id = :userId")
    void revokeAllSessions(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE UserSession s SET s.isCurrent = false WHERE s.user.id = :userId")
    void clearCurrentFlag(@Param("userId") Long userId);

    long countByUserIdAndIsActiveTrue(Long userId);
}