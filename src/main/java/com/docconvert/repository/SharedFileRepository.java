package com.docconvert.repository;

import com.docconvert.entity.SharedFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface SharedFileRepository extends JpaRepository<SharedFile, Long> {

    Optional<SharedFile> findByShareToken(String shareToken);

    List<SharedFile> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<SharedFile> findByUserIdAndIsActiveTrue(Long userId);

    List<SharedFile> findByFileId(Long fileId);

    @Query("SELECT s FROM SharedFile s WHERE s.isActive = true AND s.expiresAt IS NOT NULL AND s.expiresAt < :now")
    List<SharedFile> findExpiredShares(@Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE SharedFile s SET s.isActive = false WHERE s.expiresAt < :now")
    void deactivateExpiredShares(@Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE SharedFile s SET s.accessCount = s.accessCount + 1, s.lastAccessedAt = :now WHERE s.id = :id")
    void incrementAccessCount(@Param("id") Long id, @Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE SharedFile s SET s.downloadCount = s.downloadCount + 1 WHERE s.id = :id")
    void incrementDownloadCount(@Param("id") Long id);

    @Modifying
    @Query("DELETE FROM SharedFile sf WHERE sf.file.id = :fileId")
    void deleteByFileId(@Param("fileId") Long fileId);

    long countByUserId(Long userId);

    long countByUserIdAndIsActiveTrue(Long userId);

    @Query("SELECT SUM(s.downloadCount) FROM SharedFile s WHERE s.user.id = :userId")
    Long getTotalDownloads(@Param("userId") Long userId);
}