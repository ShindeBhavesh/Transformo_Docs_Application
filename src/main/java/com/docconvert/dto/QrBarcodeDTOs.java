package com.docconvert.dto;

import lombok.*;
import java.util.Map;

public class QrBarcodeDTOs {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QrCodeRequest {
        private QrContentType contentType;
        private String content;
        // URL
        private String url;
        // vCard
        private String firstName;
        private String lastName;
        private String phone;
        private String email;
        private String organization;
        private String title;
        private String address;
        private String website;
        // WiFi
        private String ssid;
        private String wifiPassword;
        private WifiEncryption wifiEncryption;
        private Boolean hidden;
        // Email
        private String emailTo;
        private String emailSubject;
        private String emailBody;
        // SMS
        private String smsPhone;
        private String smsMessage;
        // Geo
        private Double latitude;
        private Double longitude;
        // Event
        private String eventTitle;
        private String eventLocation;
        private String eventStart;
        private String eventEnd;
        private String eventDescription;
        // Settings
        private Integer size;
        private String foregroundColor;
        private String backgroundColor;
        private ErrorCorrectionLevel errorCorrection;
        private Integer margin;
        private String format; // PNG, JPG, SVG
        private byte[] logoImage;
        private Integer logoSize;
    }

    public enum QrContentType {
        TEXT, URL, VCARD, WIFI, EMAIL, SMS, PHONE, GEO, EVENT, BITCOIN
    }

    public enum WifiEncryption {
        WPA, WEP, NONE
    }

    public enum ErrorCorrectionLevel {
        L, M, Q, H
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BarcodeRequest {
        private BarcodeFormat format;
        private String content;
        private Integer width;
        private Integer height;
        private String foregroundColor;
        private String backgroundColor;
        private Boolean showText;
        private String imageFormat; // PNG, JPG, SVG
        private Integer margin;
        private Integer fontSize;
    }

    public enum BarcodeFormat {
        CODE_128, CODE_39, CODE_93,
        EAN_13, EAN_8, UPC_A, UPC_E,
        ITF, CODABAR,
        PDF_417, DATA_MATRIX, AZTEC,
        QR_CODE
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class QrBarcodeResponse {
        private String format;
        private String content;
        private String imageBase64;
        private String imageUrl;
        private Integer width;
        private Integer height;
        private Long fileId;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DecodeRequest {
        private Long fileId;
        private Boolean tryHarder;
        private Boolean pureBarcode;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DecodeResponse {
        private String format;
        private String content;
        private QrContentType contentType;
        private Map<String, String> parsedContent;
        private String rawContent;
        private Integer numBits;
        private String orientation;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class BulkQrRequest {
        private QrContentType contentType;
        private java.util.List<String> contents;
        private Integer size;
        private String foregroundColor;
        private String backgroundColor;
        private ErrorCorrectionLevel errorCorrection;
        private String format;
        private Boolean createZip;
    }
}