package com.docconvert.controller;

import com.docconvert.dto.FileDTOs.ApiResponse;
import com.docconvert.dto.QrBarcodeDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.entity.UserFile;
import com.docconvert.service.FileStorageService;
import com.docconvert.service.QrBarcodeService;
import com.docconvert.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/qr")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "QR & Barcode", description = "QR code and barcode generation/reading endpoints")
public class QrBarcodeController {

    private final QrBarcodeService qrBarcodeService;
    private final FileStorageService fileStorageService;
    private final UserService userService;

    @PostMapping("/generate")
    @Operation(summary = "Generate QR code", description = "Generates a QR code from various content types (URL, vCard, WiFi, etc.)")
    public ResponseEntity<ApiResponse<QrBarcodeResponse>> generateQrCode(
            @RequestBody QrCodeRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            QrBarcodeResponse response = qrBarcodeService.generateQrCode(user, request);
            return ResponseEntity.ok(ApiResponse.success("QR code generated successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to generate QR code: " + e.getMessage()));
        }
    }

    @PostMapping("/barcode")
    @Operation(summary = "Generate barcode", description = "Generates barcode in various formats (Code128, EAN, UPC, etc.)")
    public ResponseEntity<ApiResponse<QrBarcodeResponse>> generateBarcode(
            @RequestBody BarcodeRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            QrBarcodeResponse response = qrBarcodeService.generateBarcode(user, request);
            return ResponseEntity.ok(ApiResponse.success("Barcode generated successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to generate barcode: " + e.getMessage()));
        }
    }

    @PostMapping("/decode/{fileId}")
    @Operation(summary = "Decode QR/Barcode", description = "Reads QR code or barcode from image")
    public ResponseEntity<ApiResponse<DecodeResponse>> decodeQrBarcode(
            @PathVariable Long fileId,
            @RequestBody(required = false) DecodeRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(fileId);

            if (!sourceFile.getUser().getId().equals(user.getId())) {
                throw new RuntimeException("Access denied");
            }

            if (request == null) {
                request = new DecodeRequest();
            }

            DecodeResponse response = qrBarcodeService.decodeQrBarcode(sourceFile, request);
            return ResponseEntity.ok(ApiResponse.success("Decoded successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to decode: " + e.getMessage()));
        }
    }

    @PostMapping("/bulk")
    @Operation(summary = "Generate multiple QR codes", description = "Generates multiple QR codes and returns as ZIP")
    public ResponseEntity<byte[]> generateBulkQrCodes(
            @RequestBody BulkQrRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            byte[] zipData = qrBarcodeService.generateBulkQrCodes(user, request);

            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"qrcodes_" + System.currentTimeMillis() + ".zip\"")
                    .body(zipData);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }
}