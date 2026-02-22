package com.docconvert.dto;

import lombok.*;
import java.util.List;
import java.util.Map;

public class PdfOperationDTOs {

    // ==================== WATERMARK ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class WatermarkRequest {
        private Long fileId;
        private WatermarkType type;
        private String text;
        private byte[] imageData;
        private String imagePath;
        private WatermarkPosition position;
        private Float opacity;
        private Integer rotation;
        private String fontName;
        private Integer fontSize;
        private String fontColor;
        private Boolean allPages;
        private String pageRange;
        private Float offsetX;
        private Float offsetY;
        private Boolean tile;
        private Integer tileSpacingX;
        private Integer tileSpacingY;
    }

    public enum WatermarkType {
        TEXT, IMAGE
    }

    public enum WatermarkPosition {
        CENTER, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT,
        TOP_CENTER, BOTTOM_CENTER, LEFT_CENTER, RIGHT_CENTER, DIAGONAL
    }

    // ==================== PASSWORD PROTECTION ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PasswordProtectRequest {
        private Long fileId;
        private String userPassword;
        private String ownerPassword;
        private Boolean allowPrinting;
        private Boolean allowCopying;
        private Boolean allowModifying;
        private Boolean allowAnnotations;
        private Boolean allowFormFilling;
        private Boolean allowScreenReaders;
        private Boolean allowAssembly;
        private EncryptionLevel encryptionLevel;
    }

    public enum EncryptionLevel {
        AES_128, AES_256, RC4_128
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UnlockPdfRequest {
        private Long fileId;
        private String password;
    }

    // ==================== ROTATION ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RotateRequest {
        private Long fileId;
        private Integer degrees; // 90, 180, 270
        private String pageRange;
    }

    // ==================== PAGE REORDER ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReorderPagesRequest {
        private Long fileId;
        private List<Integer> newOrder;
    }

    // ==================== PAGE NUMBERS ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AddPageNumbersRequest {
        private Long fileId;
        private PageNumberPosition position;
        private String format; // {page}, {page}/{total}, Page {page} of {total}
        private Integer startNumber;
        private String pageRange;
        private String fontName;
        private Integer fontSize;
        private String fontColor;
        private Float marginX;
        private Float marginY;
    }

    public enum PageNumberPosition {
        TOP_LEFT, TOP_CENTER, TOP_RIGHT,
        BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT
    }

    // ==================== HEADER/FOOTER ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AddHeaderFooterRequest {
        private Long fileId;
        private String headerLeft;
        private String headerCenter;
        private String headerRight;
        private String footerLeft;
        private String footerCenter;
        private String footerRight;
        private String fontName;
        private Integer fontSize;
        private String fontColor;
        private Float marginTop;
        private Float marginBottom;
        private Float marginLeft;
        private Float marginRight;
        private String pageRange;
        private Boolean differentFirstPage;
        private Boolean differentOddEven;
    }

    // ==================== GRAYSCALE ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class GrayscaleRequest {
        private Long fileId;
        private String pageRange;
    }

    // ==================== PDF/A CONVERSION ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PdfAConversionRequest {
        private Long fileId;
        private PdfAConformance conformance;
    }

    public enum PdfAConformance {
        PDF_A_1A, PDF_A_1B, PDF_A_2A, PDF_A_2B, PDF_A_3A, PDF_A_3B
    }

    // ==================== FLATTEN ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FlattenRequest {
        private Long fileId;
        private Boolean flattenForms;
        private Boolean flattenAnnotations;
        private Boolean flattenLayers;
    }

    // ==================== REDACTION ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RedactionRequest {
        private Long fileId;
        private List<RedactionArea> areas;
        private List<String> searchTerms;
        private Boolean useRegex;
        private String redactionColor;
        private String overlayText;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RedactionArea {
        private Integer page;
        private Float x;
        private Float y;
        private Float width;
        private Float height;
    }

    // ==================== BOOKMARKS ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BookmarkRequest {
        private Long fileId;
        private List<BookmarkItem> bookmarks;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BookmarkItem {
        private String title;
        private Integer page;
        private List<BookmarkItem> children;
        private Boolean bold;
        private Boolean italic;
        private String color;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BookmarkResponse {
        private Long fileId;
        private List<BookmarkItem> bookmarks;
    }

    // ==================== PDF INFO ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PdfInfoResponse {
        private Long fileId;
        private String fileName;
        private Long fileSize;
        private Integer pageCount;
        private String pdfVersion;
        private Boolean isEncrypted;
        private Boolean isLinearized;
        private Boolean hasSignatures;
        private Boolean hasForms;
        private Boolean hasAnnotations;
        private Boolean hasBookmarks;
        private Boolean hasEmbeddedFiles;
        private String pageSize;
        private String title;
        private String author;
        private String subject;
        private String keywords;
        private String creator;
        private String producer;
        private String creationDate;
        private String modificationDate;
        private Map<String, Boolean> permissions;
    }

    // ==================== DIGITAL SIGNATURE ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SignPdfRequest {
        private Long fileId;
        private byte[] certificateData;
        private String certificatePassword;
        private String reason;
        private String location;
        private String contact;
        private Integer page;
        private Float x;
        private Float y;
        private Float width;
        private Float height;
        private Boolean visible;
        private byte[] signatureImage;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SignatureInfo {
        private String signerName;
        private String reason;
        private String location;
        private String signDate;
        private Boolean isValid;
        private Boolean coverWholeDocument;
        private String revisionInfo;
    }

    // ==================== FORM OPERATIONS ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FillFormRequest {
        private Long fileId;
        private Map<String, String> fields;
        private Boolean flatten;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FormFieldInfo {
        private String name;
        private String type;
        private String value;
        private Boolean required;
        private Boolean readOnly;
        private List<String> options;
        private Integer page;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FormInfoResponse {
        private Long fileId;
        private List<FormFieldInfo> fields;
        private Boolean hasXfa;
    }

    // ==================== PDF TO EXCEL ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PdfToExcelRequest {
        private Long fileId;
        private String pageRange;
        private Boolean detectTables;
        private Boolean includeImages;
    }

    // ==================== ANNOTATION ====================
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AddAnnotationRequest {
        private Long fileId;
        private List<Annotation> annotations;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Annotation {
        private AnnotationType type;
        private Integer page;
        private Float x;
        private Float y;
        private Float width;
        private Float height;
        private String content;
        private String color;
        private Float opacity;
        private String author;
        private List<Float[]> points; // For lines, polygons
    }

    public enum AnnotationType {
        HIGHLIGHT, UNDERLINE, STRIKEOUT, SQUIGGLY,
        TEXT_NOTE, STICKY_NOTE,
        RECTANGLE, CIRCLE, LINE, ARROW, POLYGON,
        FREEHAND, STAMP, LINK
    }
}