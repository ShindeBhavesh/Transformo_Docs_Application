package com.docconvert.controller;

import com.docconvert.dto.FileDTOs.ApiResponse;
import com.docconvert.dto.FileDTOs.ConversionResponse;
import com.docconvert.dto.PdfOperationDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.entity.UserFile;
import com.docconvert.service.FileStorageService;
import com.docconvert.service.PdfOperationsService;
import com.docconvert.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/pdf")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "PDF Operations", description = "Advanced PDF manipulation endpoints")
public class PdfOperationsController {

    private final PdfOperationsService pdfOperationsService;
    private final FileStorageService fileStorageService;
    private final UserService userService;

    @PostMapping("/watermark")
    @Operation(summary = "Add watermark to PDF", description = "Adds text or image watermark to PDF pages")
    public ResponseEntity<ApiResponse<ConversionResponse>> addWatermark(
            @RequestBody WatermarkRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = pdfOperationsService.addWatermark(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Watermark added successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to add watermark: " + e.getMessage()));
        }
    }

    @PostMapping("/protect")
    @Operation(summary = "Add password protection", description = "Encrypts PDF with password and sets permissions")
    public ResponseEntity<ApiResponse<ConversionResponse>> protectPdf(
            @RequestBody PasswordProtectRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = pdfOperationsService.protectPdf(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("PDF protected successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to protect PDF: " + e.getMessage()));
        }
    }

    @PostMapping("/unlock")
    @Operation(summary = "Remove password from PDF", description = "Removes password protection from PDF")
    public ResponseEntity<ApiResponse<ConversionResponse>> unlockPdf(
            @RequestBody UnlockPdfRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = pdfOperationsService.unlockPdf(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("PDF unlocked successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to unlock PDF: " + e.getMessage()));
        }
    }

    @PostMapping("/rotate")
    @Operation(summary = "Rotate PDF pages", description = "Rotates specified pages by 90, 180, or 270 degrees")
    public ResponseEntity<ApiResponse<ConversionResponse>> rotatePdf(
            @RequestBody RotateRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = pdfOperationsService.rotatePdf(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("PDF rotated successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to rotate PDF: " + e.getMessage()));
        }
    }

    @PostMapping("/reorder")
    @Operation(summary = "Reorder PDF pages", description = "Rearranges PDF pages in custom order")
    public ResponseEntity<ApiResponse<ConversionResponse>> reorderPages(
            @RequestBody ReorderPagesRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = pdfOperationsService.reorderPages(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Pages reordered successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to reorder pages: " + e.getMessage()));
        }
    }

    @PostMapping("/page-numbers")
    @Operation(summary = "Add page numbers", description = "Adds page numbers to PDF")
    public ResponseEntity<ApiResponse<ConversionResponse>> addPageNumbers(
            @RequestBody AddPageNumbersRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = pdfOperationsService.addPageNumbers(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Page numbers added successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to add page numbers: " + e.getMessage()));
        }
    }

    @PostMapping("/header-footer")
    @Operation(summary = "Add header/footer", description = "Adds custom header and footer to PDF pages")
    public ResponseEntity<ApiResponse<ConversionResponse>> addHeaderFooter(
            @RequestBody AddHeaderFooterRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = pdfOperationsService.addHeaderFooter(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Header/footer added successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to add header/footer: " + e.getMessage()));
        }
    }

    @PostMapping("/grayscale")
    @Operation(summary = "Convert to grayscale", description = "Converts PDF to black and white")
    public ResponseEntity<ApiResponse<ConversionResponse>> convertToGrayscale(
            @RequestBody GrayscaleRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = pdfOperationsService.convertToGrayscale(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Converted to grayscale successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to convert: " + e.getMessage()));
        }
    }

    @PostMapping("/flatten")
    @Operation(summary = "Flatten PDF", description = "Flattens forms and annotations in PDF")
    public ResponseEntity<ApiResponse<ConversionResponse>> flattenPdf(
            @RequestBody FlattenRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = pdfOperationsService.flattenPdf(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("PDF flattened successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to flatten PDF: " + e.getMessage()));
        }
    }

    @GetMapping("/info/{fileId}")
    @Operation(summary = "Get PDF info", description = "Returns detailed information about a PDF file")
    public ResponseEntity<ApiResponse<PdfInfoResponse>> getPdfInfo(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(fileId);
            validateFileOwnership(sourceFile, user);
            PdfInfoResponse response = pdfOperationsService.getPdfInfo(sourceFile, user);
            return ResponseEntity.ok(ApiResponse.success(response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to get PDF info: " + e.getMessage()));
        }
    }

    private void validateFileOwnership(UserFile file, User user) {
        if (!file.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }
    }
}