package com.docconvert.dto;

import lombok.*;
import java.util.List;
import java.util.Map;

public class AnalyticsDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class UsageDashboard {
        private StorageAnalytics storage;
        private ConversionAnalytics conversions;
        private FileAnalytics files;
        private ActivitySummary activity;
        private List<DailyUsage> dailyUsage;
        private List<TopConversion> topConversions;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StorageAnalytics {
        private Long totalUsed;
        private Long totalLimit;
        private Integer usagePercent;
        private String formattedUsed;
        private String formattedLimit;
        private Map<String, Long> usageByType;
        private List<StorageTrend> trends;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StorageTrend {
        private String date;
        private Long used;
        private Long added;
        private Long deleted;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ConversionAnalytics {
        private Long totalConversions;
        private Long successfulConversions;
        private Long failedConversions;
        private Double successRate;
        private Long averageProcessingTime;
        private Map<String, Long> conversionsByType;
        private Map<String, Long> conversionsByStatus;
        private List<ConversionTrend> trends;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ConversionTrend {
        private String date;
        private Long count;
        private Long successCount;
        private Long failedCount;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FileAnalytics {
        private Long totalFiles;
        private Long totalUploaded;
        private Long totalConverted;
        private Long totalShared;
        private Map<String, Long> filesByType;
        private Map<String, Long> filesBySize;
        private List<FileTypeStat> topFileTypes;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FileTypeStat {
        private String type;
        private Long count;
        private Long totalSize;
        private Double percentage;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ActivitySummary {
        private Long uploads;
        private Long downloads;
        private Long shares;
        private Long conversions;
        private Long ocrScans;
        private Long apiCalls;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DailyUsage {
        private String date;
        private Long uploads;
        private Long conversions;
        private Long downloads;
        private Long storage;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TopConversion {
        private String type;
        private Long count;
        private Double percentage;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class UsageReport {
        private String reportId;
        private String period;
        private String startDate;
        private String endDate;
        private String generatedAt;
        private UsageDashboard data;
        private String downloadUrl;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GenerateReportRequest {
        private String period; // daily, weekly, monthly, custom
        private String startDate;
        private String endDate;
        private String format; // pdf, csv, json
        private List<String> sections;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ActivityLogEntry {
        private Long id;
        private String type;
        private String description;
        private String entityType;
        private Long entityId;
        private String ipAddress;
        private String location;
        private String device;
        private String timestamp;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ActivityLogResponse {
        private List<ActivityLogEntry> activities;
        private Long totalCount;
        private Integer currentPage;
        private Integer totalPages;
    }
}