package com.docconvert.repository;

import com.docconvert.entity.User;
import com.docconvert.entity.UserFile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserFileRepository extends JpaRepository<UserFile, Long>, JpaSpecificationExecutor<UserFile> {

    List<UserFile> findByUserOrderByUploadedAtDesc(User user);

    List<UserFile> findByUserIdOrderByUploadedAtDesc(Long userId);

    Page<UserFile> findByUserIdAndIsDeletedFalseOrderByUploadedAtDesc(Long userId, Pageable pageable);

    List<UserFile> findByUserIdAndIsDeletedFalseOrderByUploadedAtDesc(Long userId);

    List<UserFile> findByUserIdAndIsFavoriteTrueAndIsDeletedFalse(Long userId);

    List<UserFile> findByUserIdAndIsDeletedTrue(Long userId);

    List<UserFile> findByFolderIdAndIsDeletedFalse(Long folderId);

    List<UserFile> findByUserIdAndFolderIsNullAndIsDeletedFalse(Long userId);

    @Query("SELECT f FROM UserFile f WHERE f.user.id = :userId AND f.isDeleted = false " +
            "AND (LOWER(f.originalName) LIKE LOWER(CONCAT('%', :query, '%')) " +
            "OR LOWER(f.fileType) LIKE LOWER(CONCAT('%', :query, '%')))")
    Page<UserFile> searchFiles(@Param("userId") Long userId, @Param("query") String query, Pageable pageable);

    @Query("SELECT f FROM UserFile f WHERE f.user.id = :userId AND f.isDeleted = false " +
            "AND f.fileType IN :types")
    List<UserFile> findByUserIdAndFileTypes(@Param("userId") Long userId, @Param("types") List<String> types);

    @Query("SELECT SUM(f.fileSize) FROM UserFile f WHERE f.user.id = :userId AND f.isDeleted = false")
    Long getTotalStorageByUserId(@Param("userId") Long userId);

    @Query("SELECT f.fileType, COUNT(f), SUM(f.fileSize) FROM UserFile f " +
            "WHERE f.user.id = :userId AND f.isDeleted = false GROUP BY f.fileType")
    List<Object[]> getStorageByFileType(@Param("userId") Long userId);

    long countByUserId(Long userId);

    long countByUserIdAndIsDeletedFalse(Long userId);

    long countByUserIdAndIsConvertedTrue(Long userId);

    List<UserFile> findByUserIdAndIsConverted(Long userId, Boolean isConverted);

    @Query("SELECT f FROM UserFile f WHERE f.isDeleted = true AND f.deletedAt < :date")
    List<UserFile> findFilesToPermanentlyDelete(@Param("date") LocalDateTime date);

    @Modifying
    @Query("UPDATE UserFile f SET f.isDeleted = true, f.deletedAt = :now WHERE f.id = :fileId")
    void softDelete(@Param("fileId") Long fileId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE UserFile f SET f.isDeleted = false, f.deletedAt = null WHERE f.id = :fileId")
    void restore(@Param("fileId") Long fileId);

    @Modifying
    @Query("UPDATE UserFile f SET f.isFavorite = :favorite WHERE f.id = :fileId")
    void updateFavorite(@Param("fileId") Long fileId, @Param("favorite") Boolean favorite);

    @Modifying
    @Query("UPDATE UserFile f SET f.folder.id = :folderId WHERE f.id = :fileId")
    void moveToFolder(@Param("fileId") Long fileId, @Param("folderId") Long folderId);

    @Modifying
    @Query("UPDATE UserFile f SET f.accessCount = f.accessCount + 1, f.lastAccessedAt = :now WHERE f.id = :fileId")
    void incrementAccessCount(@Param("fileId") Long fileId, @Param("now") LocalDateTime now);

    @Query("SELECT f FROM UserFile f WHERE f.user.id = :userId AND f.isDeleted = false " +
            "ORDER BY f.lastAccessedAt DESC")
    List<UserFile> findRecentFiles(@Param("userId") Long userId, Pageable pageable);

    @Query("SELECT f FROM UserFile f JOIN f.tags t WHERE t.id = :tagId AND f.isDeleted = false")
    List<UserFile> findByTagId(@Param("tagId") Long tagId);

    Optional<UserFile> findByChecksum(String checksum);

    @Query("SELECT COUNT(f) FROM UserFile f WHERE f.user.id = :userId AND f.uploadedAt >= :date")
    long countUploadsInPeriod(@Param("userId") Long userId, @Param("date") LocalDateTime date);
}