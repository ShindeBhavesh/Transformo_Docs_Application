package com.docconvert.dto;

import lombok.*;
import java.util.List;
import java.util.Map;

public class FileDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FileResponse {
        private Long id;
        private String fileName;
        private String originalName;
        private Long fileSize;
        private String formattedSize;
        private String fileType;
        private String mimeType;
        private String s3Url;
        private String thumbnailUrl;
        private Boolean isConverted;
        private Boolean isFavorite;
        private Boolean isDeleted;
        private Integer pageCount;
        private Integer width;
        private Integer height;
        private Long folderId;
        private String folderPath;
        private List<TagDTO> tags;
        private String uploadedAt;
        private String lastAccessedAt;
        private Integer accessCount;
        private Integer version;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FileUploadResponse {
        private Long id;
        private String fileName;
        private String originalName;
        private Long fileSize;
        private String fileType;
        private String thumbnailUrl;
        private String uploadedAt;
        private FileMetadataDTO metadata;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FileMetadataDTO {
        private Long fileId;
        private String fileName;
        private Long fileSize;
        private String formattedSize;
        private String mimeType;
        private String fileType;
        private String title;
        private String author;
        private String subject;
        private String keywords;
        private String creator;
        private String producer;
        private String creationDate;
        private String modificationDate;
        private Integer pageCount;
        private Integer wordCount;
        private Integer characterCount;
        private Integer paragraphCount;
        private String pdfVersion;
        private Boolean isEncrypted;
        private Boolean isTagged;
        private String pageSize;
        private Integer width;
        private Integer height;
        private String colorSpace;
        private Integer dpi;
        private String compression;
        private Integer sheetCount;
        private List<String> sheetNames;
        private Integer slideCount;
        private Boolean hasNotes;
        private Map<String, String> customProperties;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ConversionRequest {
        private String conversionType;
        private String pageRange;
        private String compressionLevel;
        private List<Long> fileIds;
        private Map<String, Object> options;
        private Long presetId;
        private Boolean async;
        private String webhookUrl;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ConversionResponse {
        private Long id;
        private String conversionType;
        private String sourceFileName;
        private String convertedFileName;
        private Long sourceFileSize;
        private Long convertedFileSize;
        private Double compressionRatio;
        private String status;
        private Integer progress;
        private String downloadUrl;
        private Long convertedFileId;
        private String startedAt;
        private String completedAt;
        private Long processingTimeMs;
        private String errorMessage;
        private FileMetadataDTO sourceMetadata;
        private FileMetadataDTO convertedMetadata;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BatchConversionRequest {
        private List<Long> fileIds;
        private String conversionType;
        private Map<String, Object> options;
        private Long presetId;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BatchConversionResponse {
        private String batchId;
        private Integer totalFiles;
        private Integer completedFiles;
        private Integer failedFiles;
        private String status;
        private List<ConversionResponse> results;
        private String startedAt;
        private String completedAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ShareRequest {
        private Long fileId;
        private Integer expirationHours;
        private Integer maxDownloads;
        private String password;
        private Boolean allowPreview;
        private Boolean notifyOnDownload;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ShareResponse {
        private Long id;
        private String shareToken;
        private String shareUrl;
        private String shortUrl;
        private String expiresAt;
        private Integer maxDownloads;
        private Integer downloadCount;
        private Boolean hasPassword;
        private Boolean allowPreview;
        private String fileName;
        private Long fileSize;
        private String createdAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class OcrResponse {
        private Long id;
        private String extractedText;
        private Double confidence;
        private String language;
        private String detectedLanguages;
        private Integer wordCount;
        private Integer characterCount;
        private Integer pageCount;
        private Long processingTimeMs;
        private String sourceFileName;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DashboardStats {
        private Long totalFiles;
        private Long totalConversions;
        private Long totalStorage;
        private Long storageLimit;
        private Long ocrScans;
        private Long sharedFiles;
        private String formattedStorage;
        private String formattedStorageLimit;
        private Integer storageUsagePercent;
        private Map<String, Long> conversionsByType;
        private Map<String, Long> filesByType;
        private List<ActivityDTO> recentActivity;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ActivityDTO {
        private String type;
        private String description;
        private String fileName;
        private String timestamp;
        private String icon;
        private String color;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FolderDTO {
        private Long id;
        private String name;
        private String description;
        private String color;
        private String icon;
        private String path;
        private Long parentId;
        private Integer fileCount;
        private Integer subFolderCount;
        private String createdAt;
        private String updatedAt;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateFolderRequest {
        private String name;
        private String description;
        private String color;
        private String icon;
        private Long parentId;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TagDTO {
        private Long id;
        private String name;
        private String color;
        private String description;
        private Integer fileCount;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CreateTagRequest {
        private String name;
        private String color;
        private String description;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SearchRequest {
        private String query;
        private List<String> fileTypes;
        private List<Long> tagIds;
        private Long folderId;
        private Boolean includeSubfolders;
        private String dateFrom;
        private String dateTo;
        private Long minSize;
        private Long maxSize;
        private Boolean favoritesOnly;
        private String sortBy;
        private String sortOrder;
        private Integer page;
        private Integer size;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SearchResponse {
        private List<FileResponse> files;
        private Long totalCount;
        private Integer totalPages;
        private Integer currentPage;
        private Map<String, Long> facets;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ApiResponse<T> {
        private boolean success;
        private String message;
        private T data;
        private String timestamp;
        private String requestId;
        private Map<String, Object> meta;

        public static <T> ApiResponse<T> success(T data) {
            return ApiResponse.<T>builder()
                    .success(true)
                    .data(data)
                    .timestamp(java.time.Instant.now().toString())
                    .build();
        }

        public static <T> ApiResponse<T> success(String message, T data) {
            return ApiResponse.<T>builder()
                    .success(true)
                    .message(message)
                    .data(data)
                    .timestamp(java.time.Instant.now().toString())
                    .build();
        }

        public static <T> ApiResponse<T> error(String message) {
            return ApiResponse.<T>builder()
                    .success(false)
                    .message(message)
                    .timestamp(java.time.Instant.now().toString())
                    .build();
        }

        public static <T> ApiResponse<T> error(String message, Map<String, Object> meta) {
            return ApiResponse.<T>builder()
                    .success(false)
                    .message(message)
                    .meta(meta)
                    .timestamp(java.time.Instant.now().toString())
                    .build();
        }
    }
}