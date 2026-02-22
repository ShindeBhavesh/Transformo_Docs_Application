package com.docconvert.repository;

import com.docconvert.entity.ApiKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {

    List<ApiKey> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<ApiKey> findByUserIdAndIsActiveTrue(Long userId);

    Optional<ApiKey> findByKeyPrefix(String keyPrefix);

    @Query("SELECT a FROM ApiKey a WHERE a.keyHash = :keyHash AND a.isActive = true")
    Optional<ApiKey> findByKeyHash(@Param("keyHash") String keyHash);

    @Query("SELECT a FROM ApiKey a WHERE a.isActive = true AND a.expiresAt IS NOT NULL AND a.expiresAt < :now")
    List<ApiKey> findExpiredKeys(@Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE ApiKey a SET a.lastUsedAt = :now, a.lastUsedIp = :ip, a.usageCount = a.usageCount + 1 WHERE a.id = :id")
    void updateLastUsed(@Param("id") Long id, @Param("now") LocalDateTime now, @Param("ip") String ip);

    @Modifying
    @Query("UPDATE ApiKey a SET a.isActive = false WHERE a.expiresAt < :now")
    void deactivateExpiredKeys(@Param("now") LocalDateTime now);

    long countByUserIdAndIsActiveTrue(Long userId);

    boolean existsByUserIdAndName(Long userId, String name);
}