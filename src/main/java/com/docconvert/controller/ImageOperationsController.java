package com.docconvert.controller;

import com.docconvert.dto.FileDTOs.ApiResponse;
import com.docconvert.dto.FileDTOs.ConversionResponse;
import com.docconvert.dto.ImageOperationDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.entity.UserFile;
import com.docconvert.service.FileStorageService;
import com.docconvert.service.ImageOperationsService;
import com.docconvert.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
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
@RequestMapping("/api/image")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "Image Operations", description = "Image processing and conversion endpoints")
public class ImageOperationsController {

    private final ImageOperationsService imageOperationsService;
    private final FileStorageService fileStorageService;
    private final UserService userService;

    @PostMapping("/convert")
    @Operation(summary = "Convert image format", description = "Converts image between formats (JPG, PNG, WebP, etc.)")
    public ResponseEntity<ApiResponse<ConversionResponse>> convertFormat(
            @RequestBody ImageConvertRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = imageOperationsService.convertImageFormat(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Image converted successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Conversion failed: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/convert/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Convert uploaded image", description = "Uploads and converts image in one step")
    public ResponseEntity<ApiResponse<ConversionResponse>> convertUploadedImage(
            @RequestParam("file") MultipartFile file,
            @RequestParam("format") ImageFormat targetFormat,
            @RequestParam(value = "quality", defaultValue = "90") Integer quality,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user);

            ImageConvertRequest request = ImageConvertRequest.builder()
                    .fileId(userFile.getId())
                    .targetFormat(targetFormat)
                    .quality(quality)
                    .build();

            ConversionResponse response = imageOperationsService.convertImageFormat(userFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Image converted successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Conversion failed: " + e.getMessage()));
        }
    }

    @PostMapping("/compress")
    @Operation(summary = "Compress image", description = "Compresses image with quality and size options")
    public ResponseEntity<ApiResponse<ConversionResponse>> compressImage(
            @RequestBody ImageCompressRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = imageOperationsService.compressImage(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Image compressed successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Compression failed: " + e.getMessage()));
        }
    }

    @PostMapping("/resize")
    @Operation(summary = "Resize image", description = "Resizes image to specified dimensions")
    public ResponseEntity<ApiResponse<ConversionResponse>> resizeImage(
            @RequestBody ImageResizeRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = imageOperationsService.resizeImage(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Image resized successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Resize failed: " + e.getMessage()));
        }
    }

    @PostMapping("/crop")
    @Operation(summary = "Crop image", description = "Crops image to specified area")
    public ResponseEntity<ApiResponse<ConversionResponse>> cropImage(
            @RequestBody ImageCropRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = imageOperationsService.cropImage(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Image cropped successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Crop failed: " + e.getMessage()));
        }
    }

    @PostMapping("/rotate")
    @Operation(summary = "Rotate/flip image", description = "Rotates or flips image")
    public ResponseEntity<ApiResponse<ConversionResponse>> rotateImage(
            @RequestBody ImageRotateRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = imageOperationsService.rotateImage(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Image rotated successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Rotate failed: " + e.getMessage()));
        }
    }

    @PostMapping("/filter")
    @Operation(summary = "Apply filter", description = "Applies filter effect to image (grayscale, sepia, blur, etc.)")
    public ResponseEntity<ApiResponse<ConversionResponse>> applyFilter(
            @RequestBody ImageFilterRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = imageOperationsService.applyFilter(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Filter applied successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Filter failed: " + e.getMessage()));
        }
    }

    @PostMapping("/watermark")
    @Operation(summary = "Add watermark to image", description = "Adds text or image watermark")
    public ResponseEntity<ApiResponse<ConversionResponse>> addWatermark(
            @RequestBody ImageWatermarkRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(request.getFileId());
            validateFileOwnership(sourceFile, user);
            ConversionResponse response = imageOperationsService.addWatermark(sourceFile, user, request);
            return ResponseEntity.ok(ApiResponse.success("Watermark added successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Watermark failed: " + e.getMessage()));
        }
    }

    @PostMapping("/collage")
    @Operation(summary = "Create image collage", description = "Creates a collage from multiple images")
    public ResponseEntity<ApiResponse<ConversionResponse>> createCollage(
            @RequestBody ImageCollageRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<UserFile> sourceFiles = new ArrayList<>();
            for (Long fileId : request.getFileIds()) {
                UserFile file = fileStorageService.getFileById(fileId);
                validateFileOwnership(file, user);
                sourceFiles.add(file);
            }
            ConversionResponse response = imageOperationsService.createCollage(sourceFiles, user, request);
            return ResponseEntity.ok(ApiResponse.success("Collage created successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Collage failed: " + e.getMessage()));
        }
    }

    @GetMapping("/info/{fileId}")
    @Operation(summary = "Get image info", description = "Returns detailed information about an image file")
    public ResponseEntity<ApiResponse<ImageInfoResponse>> getImageInfo(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile sourceFile = fileStorageService.getFileById(fileId);
            validateFileOwnership(sourceFile, user);
            ImageInfoResponse response = imageOperationsService.getImageInfo(sourceFile);
            return ResponseEntity.ok(ApiResponse.success(response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to get info: " + e.getMessage()));
        }
    }

    private void validateFileOwnership(UserFile file, User user) {
        if (!file.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }
    }
}