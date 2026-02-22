package com.docconvert.repository;

import com.docconvert.entity.FileTag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FileTagRepository extends JpaRepository<FileTag, Long> {

    List<FileTag> findByUserIdOrderByNameAsc(Long userId);

    Optional<FileTag> findByUserIdAndName(Long userId, String name);

    boolean existsByUserIdAndName(Long userId, String name);

    @Query("SELECT t FROM FileTag t WHERE t.user.id = :userId AND LOWER(t.name) LIKE LOWER(CONCAT('%', :query, '%'))")
    List<FileTag> searchTags(@Param("userId") Long userId, @Param("query") String query);

    @Query("SELECT t, COUNT(f) FROM FileTag t LEFT JOIN t.files f WHERE t.user.id = :userId GROUP BY t ORDER BY COUNT(f) DESC")
    List<Object[]> findTagsWithFileCount(@Param("userId") Long userId);

    @Query("SELECT t FROM FileTag t JOIN t.files f WHERE f.id = :fileId")
    List<FileTag> findByFileId(@Param("fileId") Long fileId);
}