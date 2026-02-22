package com.docconvert.service;

import com.docconvert.dto.AnalyticsDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class AnalyticsService {

    private final UserFileRepository fileRepository;
    private final ConversionHistoryRepository conversionRepository;
    private final OcrResultRepository ocrRepository;
    private final SharedFileRepository shareRepository;
    private final UserActivityLogRepository activityRepository;
    private final UserRepository userRepository;

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public UsageDashboard getDashboard(User user) {
        return UsageDashboard.builder()
                .storage(getStorageAnalytics(user))
                .conversions(getConversionAnalytics(user))
                .files(getFileAnalytics(user))
                .activity(getActivitySummary(user))
                .dailyUsage(getDailyUsage(user, 30))
                .topConversions(getTopConversions(user))
                .build();
    }

    public StorageAnalytics getStorageAnalytics(User user) {
        Long totalUsed = fileRepository.getTotalStorageByUserId(user.getId());
        if (totalUsed == null) totalUsed = 0L;

        Long totalLimit = user.getStorageLimit();
        int usagePercent = totalLimit > 0 ? (int) ((totalUsed * 100) / totalLimit) : 0;

        Map<String, Long> usageByType = new HashMap<>();
        fileRepository.getStorageByFileType(user.getId()).forEach(row -> {
            String type = (String) row[0];
            Long size = ((Number) row[2]).longValue();
            usageByType.put(type, size);
        });

        return StorageAnalytics.builder()
                .totalUsed(totalUsed)
                .totalLimit(totalLimit)
                .usagePercent(usagePercent)
                .formattedUsed(formatFileSize(totalUsed))
                .formattedLimit(formatFileSize(totalLimit))
                .usageByType(usageByType)
                .build();
    }

    public ConversionAnalytics getConversionAnalytics(User user) {
        long total = conversionRepository.countByUserId(user.getId());
        long successful = conversionRepository.countByUserIdAndStatus(
                user.getId(), com.docconvert.entity.ConversionHistory.ConversionStatus.COMPLETED);
        long failed = conversionRepository.countByUserIdAndStatus(
                user.getId(), com.docconvert.entity.ConversionHistory.ConversionStatus.FAILED);

        double successRate = total > 0 ? (successful * 100.0 / total) : 0;
        Double avgTime = conversionRepository.getAverageProcessingTime(user.getId());

        Map<String, Long> byType = new HashMap<>();
        conversionRepository.countByConversionType(user.getId()).forEach(row -> {
            byType.put((String) row[0], (Long) row[1]);
        });

        Map<String, Long> byStatus = new HashMap<>();
        conversionRepository.countByStatus(user.getId()).forEach(row -> {
            byStatus.put(row[0].toString(), (Long) row[1]);
        });

        return ConversionAnalytics.builder()
                .totalConversions(total)
                .successfulConversions(successful)
                .failedConversions(failed)
                .successRate(successRate)
                .averageProcessingTime(avgTime != null ? avgTime.longValue() : 0)
                .conversionsByType(byType)
                .conversionsByStatus(byStatus)
                .build();
    }

    public FileAnalytics getFileAnalytics(User user) {
        long totalFiles = fileRepository.countByUserIdAndIsDeletedFalse(user.getId());
        long totalConverted = fileRepository.countByUserIdAndIsConvertedTrue(user.getId());
        long totalShared = shareRepository.countByUserIdAndIsActiveTrue(user.getId());

        Map<String, Long> byType = new HashMap<>();
        fileRepository.getStorageByFileType(user.getId()).forEach(row -> {
            byType.put((String) row[0], (Long) row[1]);
        });

        List<FileTypeStat> topTypes = byType.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(5)
                .map(e -> FileTypeStat.builder()
                        .type(e.getKey())
                        .count(e.getValue())
                        .percentage(totalFiles > 0 ? (e.getValue() * 100.0 / totalFiles) : 0)
                        .build())
                .collect(Collectors.toList());

        return FileAnalytics.builder()
                .totalFiles(totalFiles)
                .totalConverted(totalConverted)
                .totalShared(totalShared)
                .filesByType(byType)
                .topFileTypes(topTypes)
                .build();
    }

    public ActivitySummary getActivitySummary(User user) {
        LocalDateTime thirtyDaysAgo = LocalDateTime.now().minusDays(30);

        long uploads = fileRepository.countUploadsInPeriod(user.getId(), thirtyDaysAgo);
        long downloads = shareRepository.getTotalDownloads(user.getId());
        if (downloads == 0) downloads = 0L;
        long shares = shareRepository.countByUserId(user.getId());
        long conversions = conversionRepository.countByUserId(user.getId());
        long ocrScans = ocrRepository.countByUserId(user.getId());

        return ActivitySummary.builder()
                .uploads(uploads)
                .downloads(downloads)
                .shares(shares)
                .conversions(conversions)
                .ocrScans(ocrScans)
                .build();
    }

    public List<DailyUsage> getDailyUsage(User user, int days) {
        LocalDateTime startDate = LocalDateTime.now().minusDays(days);
        List<DailyUsage> usage = new ArrayList<>();

        List<Object[]> conversionCounts = conversionRepository.getDailyConversionCounts(user.getId(), startDate);
        Map<String, Long> conversionsByDate = new HashMap<>();
        for (Object[] row : conversionCounts) {
            conversionsByDate.put(row[0].toString(), (Long) row[1]);
        }

        for (int i = 0; i < days; i++) {
            LocalDateTime date = LocalDateTime.now().minusDays(i);
            String dateStr = date.toLocalDate().toString();

            usage.add(DailyUsage.builder()
                    .date(dateStr)
                    .conversions(conversionsByDate.getOrDefault(dateStr, 0L))
                    .uploads(0L)
                    .downloads(0L)
                    .build());
        }

        Collections.reverse(usage);
        return usage;
    }

    public List<TopConversion> getTopConversions(User user) {
        long total = conversionRepository.countByUserId(user.getId());

        return conversionRepository.countByConversionType(user.getId()).stream()
                .map(row -> TopConversion.builder()
                        .type((String) row[0])
                        .count((Long) row[1])
                        .percentage(total > 0 ? ((Long) row[1] * 100.0 / total) : 0)
                        .build())
                .sorted((a, b) -> Long.compare(b.getCount(), a.getCount()))
                .limit(5)
                .collect(Collectors.toList());
    }

    public ActivityLogResponse getActivityLog(User user, int page, int size) {
        Page<com.docconvert.entity.UserActivityLog> logPage = activityRepository
                .findByUserIdOrderByCreatedAtDesc(user.getId(), PageRequest.of(page, size));

        List<ActivityLogEntry> entries = logPage.getContent().stream()
                .map(log -> ActivityLogEntry.builder()
                        .id(log.getId())
                        .type(log.getActivityType())
                        .description(log.getDescription())
                        .entityType(log.getEntityType())
                        .entityId(log.getEntityId())
                        .ipAddress(log.getIpAddress())
                        .device(log.getDeviceType())
                        .timestamp(log.getCreatedAt().format(FORMATTER))
                        .build())
                .collect(Collectors.toList());

        return ActivityLogResponse.builder()
                .activities(entries)
                .totalCount(logPage.getTotalElements())
                .currentPage(logPage.getNumber())
                .totalPages(logPage.getTotalPages())
                .build();
    }

    private String formatFileSize(Long bytes) {
        if (bytes == null || bytes == 0) return "0 Bytes";
        String[] sizes = {"Bytes", "KB", "MB", "GB", "TB"};
        int i = (int) Math.floor(Math.log(bytes) / Math.log(1024));
        return String.format("%.2f %s", bytes / Math.pow(1024, i), sizes[i]);
    }
}