package com.docconvert.repository;

import com.docconvert.entity.FileFolder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface FileFolderRepository extends JpaRepository<FileFolder, Long> {

    List<FileFolder> findByUserIdAndParentIsNullAndIsDeletedFalseOrderByNameAsc(Long userId);

    List<FileFolder> findByUserIdAndIsDeletedFalseOrderByNameAsc(Long userId);

    List<FileFolder> findByParentIdAndIsDeletedFalseOrderByNameAsc(Long parentId);

    List<FileFolder> findByUserIdAndIsDeletedTrue(Long userId);

    Optional<FileFolder> findByUserIdAndName(Long userId, String name);

    Optional<FileFolder> findByUserIdAndParentIdAndName(Long userId, Long parentId, String name);

    boolean existsByUserIdAndParentIdAndName(Long userId, Long parentId, String name);

    @Query("SELECT f FROM FileFolder f WHERE f.user.id = :userId AND f.path LIKE :pathPrefix%")
    List<FileFolder> findByUserIdAndPathStartsWith(@Param("userId") Long userId, @Param("pathPrefix") String pathPrefix);

    @Modifying
    @Query("UPDATE FileFolder f SET f.isDeleted = true, f.deletedAt = :now WHERE f.id = :folderId")
    void softDelete(@Param("folderId") Long folderId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("UPDATE FileFolder f SET f.isDeleted = false, f.deletedAt = null WHERE f.id = :folderId")
    void restore(@Param("folderId") Long folderId);

    @Modifying
    @Query("UPDATE FileFolder f SET f.parent.id = :newParentId WHERE f.id = :folderId")
    void moveFolder(@Param("folderId") Long folderId, @Param("newParentId") Long newParentId);

    @Query("SELECT COUNT(f) FROM UserFile f WHERE f.folder.id = :folderId AND f.isDeleted = false")
    long countFilesInFolder(@Param("folderId") Long folderId);

    @Query("SELECT COUNT(f) FROM FileFolder f WHERE f.parent.id = :folderId AND f.isDeleted = false")
    long countSubFolders(@Param("folderId") Long folderId);
}