package com.docconvert.dto;

import lombok.*;
import java.util.List;

public class ImageOperationDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ImageConvertRequest {
        private Long fileId;
        private ImageFormat targetFormat;
        private Integer quality; // 1-100
        private Boolean preserveMetadata;
    }

    public enum ImageFormat {
        JPG, JPEG, PNG, WEBP, GIF, BMP, TIFF, ICO, SVG
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ImageCompressRequest {
        private Long fileId;
        private Integer quality; // 1-100
        private Integer maxWidth;
        private Integer maxHeight;
        private Boolean preserveAspectRatio;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ImageResizeRequest {
        private Long fileId;
        private Integer width;
        private Integer height;
        private ResizeMode mode;
        private String backgroundColor;
    }

    public enum ResizeMode {
        FIT, FILL, STRETCH, CONTAIN, COVER
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ImageCropRequest {
        private Long fileId;
        private Integer x;
        private Integer y;
        private Integer width;
        private Integer height;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ImageRotateRequest {
        private Long fileId;
        private Integer degrees;
        private Boolean flip;
        private FlipDirection flipDirection;
        private String backgroundColor;
    }

    public enum FlipDirection {
        HORIZONTAL, VERTICAL, BOTH
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ImageFilterRequest {
        private Long fileId;
        private FilterType filter;
        private Float intensity; // 0.0 - 1.0
    }

    public enum FilterType {
        GRAYSCALE, SEPIA, INVERT, BLUR, SHARPEN,
        BRIGHTNESS, CONTRAST, SATURATION,
        EMBOSS, EDGE_DETECT, POSTERIZE, SOLARIZE,
        VINTAGE, COOL, WARM, DRAMATIC
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ImageWatermarkRequest {
        private Long fileId;
        private WatermarkType type;
        private String text;
        private Long watermarkImageId;
        private Position position;
        private Float opacity;
        private Integer fontSize;
        private String fontColor;
        private String fontName;
        private Integer rotation;
        private Float scale;
        private Integer marginX;
        private Integer marginY;
    }

    public enum WatermarkType {
        TEXT, IMAGE
    }

    public enum Position {
        CENTER, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT,
        TOP_CENTER, BOTTOM_CENTER, LEFT_CENTER, RIGHT_CENTER
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ImageInfoResponse {
        private Long fileId;
        private String fileName;
        private Long fileSize;
        private String format;
        private Integer width;
        private Integer height;
        private String colorSpace;
        private Integer bitDepth;
        private Boolean hasAlpha;
        private Boolean isAnimated;
        private Integer frameCount;
        private Integer dpiX;
        private Integer dpiY;
        private String orientation;
        private ImageMetadata metadata;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ImageMetadata {
        private String cameraMake;
        private String cameraModel;
        private String dateTime;
        private String exposureTime;
        private String aperture;
        private String iso;
        private String focalLength;
        private String flash;
        private String gpsLatitude;
        private String gpsLongitude;
        private String software;
        private String copyright;
        private String artist;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BulkImageRequest {
        private List<Long> fileIds;
        private ImageOperation operation;
        private ImageConvertRequest convertOptions;
        private ImageCompressRequest compressOptions;
        private ImageResizeRequest resizeOptions;
    }

    public enum ImageOperation {
        CONVERT, COMPRESS, RESIZE
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RemoveBackgroundRequest {
        private Long fileId;
        private String backgroundColor;
        private Float tolerance;
        private Boolean featherEdges;
        private Integer featherRadius;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ImageCollageRequest {
        private List<Long> fileIds;
        private CollageLayout layout;
        private Integer columns;
        private Integer rows;
        private Integer spacing;
        private String backgroundColor;
        private Integer width;
        private Integer height;
    }

    public enum CollageLayout {
        GRID, HORIZONTAL, VERTICAL, MOSAIC, CUSTOM
    }
}