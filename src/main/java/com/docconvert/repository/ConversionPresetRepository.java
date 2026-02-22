package com.docconvert.repository;

import com.docconvert.entity.ConversionPreset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConversionPresetRepository extends JpaRepository<ConversionPreset, Long> {

    List<ConversionPreset> findByUserIdOrderByUsageCountDesc(Long userId);

    List<ConversionPreset> findByUserIdAndConversionType(Long userId, String conversionType);

    Optional<ConversionPreset> findByUserIdAndName(Long userId, String name);

    Optional<ConversionPreset> findByUserIdAndIsDefaultTrue(Long userId);

    List<ConversionPreset> findByIsPublicTrueOrderByUsageCountDesc();

    @Modifying
    @Query("UPDATE ConversionPreset p SET p.usageCount = p.usageCount + 1 WHERE p.id = :id")
    void incrementUsageCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE ConversionPreset p SET p.isDefault = false WHERE p.user.id = :userId")
    void clearDefaultForUser(@Param("userId") Long userId);
}