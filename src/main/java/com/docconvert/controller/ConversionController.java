package com.docconvert.controller;

import com.docconvert.dto.FileDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.entity.UserFile;
import com.docconvert.service.ConversionService;
import com.docconvert.service.FileStorageService;
import com.docconvert.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/convert")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "Conversions", description = "Document conversion endpoints")
public class ConversionController {

    private final ConversionService conversionService;
    private final FileStorageService fileStorageService;
    private final UserService userService;

    @DeleteMapping("/history")
    @Operation(summary = "Clear conversion history", description = "Deletes all conversion history for the user")
    public ResponseEntity<ApiResponse<String>> clearHistory(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            long deletedCount = conversionService.clearUserHistory(user);
            return ResponseEntity.ok(ApiResponse.success("Cleared " + deletedCount + " history records", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to clear history: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/word-to-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Convert Word to PDF", description = "Converts Word documents (.doc, .docx) to PDF")
    public ResponseEntity<ApiResponse<ConversionResponse>> wordToPdf(
            @Parameter(description = "Word document file")
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user);
            ConversionResponse response = conversionService.wordToPdf(userFile, user);
            return ResponseEntity.ok(ApiResponse.success("Conversion successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Conversion failed: " + e.getMessage()));
        }
    }

    @PostMapping("/word-to-pdf/{fileId}")
    @Operation(summary = "Convert Word to PDF (existing file)", description = "Converts an existing Word file to PDF")
    public ResponseEntity<ApiResponse<ConversionResponse>> wordToPdfFromExisting(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.getFileById(fileId);
            validateFileOwnership(userFile, user);
            ConversionResponse response = conversionService.wordToPdf(userFile, user);
            return ResponseEntity.ok(ApiResponse.success("Conversion successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Conversion failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/pdf-to-word", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Convert PDF to Word", description = "Converts PDF documents to Word (.docx)")
    public ResponseEntity<ApiResponse<ConversionResponse>> pdfToWord(
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user);
            ConversionResponse response = conversionService.pdfToWord(userFile, user);
            return ResponseEntity.ok(ApiResponse.success("Conversion successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Conversion failed: " + e.getMessage()));
        }
    }

    @PostMapping("/pdf-to-word/{fileId}")
    @Operation(summary = "Convert PDF to Word (existing file)")
    public ResponseEntity<ApiResponse<ConversionResponse>> pdfToWordFromExisting(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.getFileById(fileId);
            validateFileOwnership(userFile, user);
            ConversionResponse response = conversionService.pdfToWord(userFile, user);
            return ResponseEntity.ok(ApiResponse.success("Conversion successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Conversion failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/compress-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Compress PDF", description = "Compresses PDF files. Levels: low, medium, high")
    public ResponseEntity<ApiResponse<ConversionResponse>> compressPdf(
            @RequestParam("file") MultipartFile file,
            @Parameter(description = "Compression level: low, medium, high")
            @RequestParam(value = "level", defaultValue = "medium") String level,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user);
            ConversionResponse response = conversionService.compressPdf(userFile, user, level);
            return ResponseEntity.ok(ApiResponse.success("Compression successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Compression failed: " + e.getMessage()));
        }
    }

    @PostMapping("/compress-pdf/{fileId}")
    @Operation(summary = "Compress PDF (existing file)")
    public ResponseEntity<ApiResponse<ConversionResponse>> compressPdfFromExisting(
            @PathVariable Long fileId,
            @RequestParam(value = "level", defaultValue = "medium") String level,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.getFileById(fileId);
            validateFileOwnership(userFile, user);
            ConversionResponse response = conversionService.compressPdf(userFile, user, level);
            return ResponseEntity.ok(ApiResponse.success("Compression successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Compression failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/excel-to-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Convert Excel to PDF", description = "Converts Excel spreadsheets to PDF")
    public ResponseEntity<ApiResponse<ConversionResponse>> excelToPdf(
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user);
            ConversionResponse response = conversionService.excelToPdf(userFile, user);
            return ResponseEntity.ok(ApiResponse.success("Conversion successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Conversion failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/ppt-to-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Convert PowerPoint to PDF", description = "Converts PowerPoint presentations to PDF")
    public ResponseEntity<ApiResponse<ConversionResponse>> pptToPdf(
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user);
            ConversionResponse response = conversionService.pptToPdf(userFile, user);
            return ResponseEntity.ok(ApiResponse.success("Conversion successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Conversion failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/jpg-to-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Convert images to PDF", description = "Converts multiple images to a single PDF")
    public ResponseEntity<ApiResponse<ConversionResponse>> jpgToPdf(
            @RequestParam("files") MultipartFile[] files,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<UserFile> userFiles = new ArrayList<>();
            for (MultipartFile file : files) {
                userFiles.add(fileStorageService.storeFile(file, user));
            }
            ConversionResponse response = conversionService.jpgToPdf(userFiles, user);
            return ResponseEntity.ok(ApiResponse.success("Conversion successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Conversion failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/pdf-ocr", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Extract text from PDF/Image (OCR)", description = "Uses OCR to extract text from scanned documents")
    public ResponseEntity<ApiResponse<OcrResponse>> pdfOcr(
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user);
            OcrResponse response = conversionService.performOcr(userFile, user);
            return ResponseEntity.ok(ApiResponse.success("OCR successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("OCR failed: " + e.getMessage()));
        }
    }

    @PostMapping("/pdf-ocr/{fileId}")
    @Operation(summary = "Extract text (OCR) from existing file")
    public ResponseEntity<ApiResponse<OcrResponse>> pdfOcrFromExisting(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.getFileById(fileId);
            validateFileOwnership(userFile, user);
            OcrResponse response = conversionService.performOcr(userFile, user);
            return ResponseEntity.ok(ApiResponse.success("OCR successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("OCR failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/merge-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Merge PDFs", description = "Combines multiple PDF files into one")
    public ResponseEntity<ApiResponse<ConversionResponse>> mergePdfs(
            @RequestParam("files") MultipartFile[] files,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<UserFile> userFiles = new ArrayList<>();
            for (MultipartFile file : files) {
                userFiles.add(fileStorageService.storeFile(file, user));
            }
            ConversionResponse response = conversionService.mergePdfs(userFiles, user);
            return ResponseEntity.ok(ApiResponse.success("Merge successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Merge failed: " + e.getMessage()));
        }
    }

    @PostMapping("/merge-pdf/existing")
    @Operation(summary = "Merge existing PDF files")
    public ResponseEntity<ApiResponse<ConversionResponse>> mergePdfsFromExisting(
            @RequestBody ConversionRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<UserFile> userFiles = new ArrayList<>();
            for (Long fileId : request.getFileIds()) {
                UserFile file = fileStorageService.getFileById(fileId);
                validateFileOwnership(file, user);
                userFiles.add(file);
            }
            ConversionResponse response = conversionService.mergePdfs(userFiles, user);
            return ResponseEntity.ok(ApiResponse.success("Merge successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Merge failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/split-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Split PDF", description = "Extracts specified pages from PDF (e.g., '1,3,5-10')")
    public ResponseEntity<ApiResponse<ConversionResponse>> splitPdf(
            @RequestParam("file") MultipartFile file,
            @Parameter(description = "Pages to extract (e.g., '1,3,5-10')")
            @RequestParam("pageRange") String pageRange,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user);
            ConversionResponse response = conversionService.splitPdf(userFile, user, pageRange);
            return ResponseEntity.ok(ApiResponse.success("Split successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Split failed: " + e.getMessage()));
        }
    }

    @PostMapping("/split-pdf/{fileId}")
    @Operation(summary = "Split PDF (existing file)")
    public ResponseEntity<ApiResponse<ConversionResponse>> splitPdfFromExisting(
            @PathVariable Long fileId,
            @RequestParam("pageRange") String pageRange,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.getFileById(fileId);
            validateFileOwnership(userFile, user);
            ConversionResponse response = conversionService.splitPdf(userFile, user, pageRange);
            return ResponseEntity.ok(ApiResponse.success("Split successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Split failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/delete-pages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Delete PDF pages", description = "Removes specified pages from PDF")
    public ResponseEntity<ApiResponse<ConversionResponse>> deletePages(
            @RequestParam("file") MultipartFile file,
            @RequestParam("pageRange") String pageRange,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user);
            ConversionResponse response = conversionService.deletePdfPages(userFile, user, pageRange);
            return ResponseEntity.ok(ApiResponse.success("Pages deleted successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Delete pages failed: " + e.getMessage()));
        }
    }

    @PostMapping("/delete-pages/{fileId}")
    @Operation(summary = "Delete PDF pages (existing file)")
    public ResponseEntity<ApiResponse<ConversionResponse>> deletePagesFromExisting(
            @PathVariable Long fileId,
            @RequestParam("pageRange") String pageRange,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.getFileById(fileId);
            validateFileOwnership(userFile, user);
            ConversionResponse response = conversionService.deletePdfPages(userFile, user, pageRange);
            return ResponseEntity.ok(ApiResponse.success("Pages deleted successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Delete pages failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/extract-pages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Extract PDF pages", description = "Extracts specified pages from PDF")
    public ResponseEntity<ApiResponse<ConversionResponse>> extractPages(
            @RequestParam("file") MultipartFile file,
            @RequestParam("pageRange") String pageRange,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user);
            ConversionResponse response = conversionService.extractPdfPages(userFile, user, pageRange);
            return ResponseEntity.ok(ApiResponse.success("Pages extracted successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Extract pages failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/pdf-to-ppt", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Convert PDF to PowerPoint", description = "Converts PDF to PowerPoint slides")
    public ResponseEntity<ApiResponse<ConversionResponse>> pdfToPpt(
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user);
            ConversionResponse response = conversionService.pdfToPpt(userFile, user);
            return ResponseEntity.ok(ApiResponse.success("Conversion successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Conversion failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/pdf-to-jpg", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Convert PDF to images", description = "Converts PDF pages to JPG images (returns ZIP)")
    public ResponseEntity<ApiResponse<ConversionResponse>> pdfToJpg(
            @RequestParam("file") MultipartFile file,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user);
            ConversionResponse response = conversionService.pdfToJpg(userFile, user);
            return ResponseEntity.ok(ApiResponse.success("Conversion successful", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Conversion failed: " + e.getMessage()));
        }
    }

    @GetMapping("/history")
    @Operation(summary = "Get conversion history", description = "Returns user's conversion history")
    public ResponseEntity<ApiResponse<List<ConversionResponse>>> getHistory(Authentication authentication) {
        User user = userService.getUserByUsername(authentication.getName());
        List<ConversionResponse> history = conversionService.getConversionHistory(user);
        return ResponseEntity.ok(ApiResponse.success(history));
    }

    @GetMapping("/stats")
    @Operation(summary = "Get conversion stats", description = "Returns conversion statistics")
    public ResponseEntity<ApiResponse<DashboardStats>> getStats(Authentication authentication) {
        User user = userService.getUserByUsername(authentication.getName());
        DashboardStats stats = conversionService.getStats(user);
        return ResponseEntity.ok(ApiResponse.success(stats));
    }

    private void validateFileOwnership(UserFile file, User user) {
        if (!file.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied: You don't have permission to access this file");
        }
    }
}