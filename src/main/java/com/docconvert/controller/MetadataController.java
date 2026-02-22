package com.docconvert.controller;

import com.docconvert.dto.FileDTOs.ApiResponse;
import com.docconvert.dto.FileDTOs.FileMetadataDTO;
import com.docconvert.entity.User;
import com.docconvert.service.MetadataService;
import com.docconvert.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/metadata")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "Metadata", description = "File metadata extraction endpoints")
public class MetadataController {

    private final MetadataService metadataService;
    private final UserService userService;

    @GetMapping("/{fileId}")
    @Operation(summary = "Get file metadata", description = "Extracts and returns metadata from a file")
    public ResponseEntity<ApiResponse<FileMetadataDTO>> getMetadata(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            FileMetadataDTO metadata = metadataService.extractMetadata(fileId, user);
            return ResponseEntity.ok(ApiResponse.success(metadata));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @PostMapping("/batch")
    @Operation(summary = "Get batch metadata", description = "Extracts metadata from multiple files")
    public ResponseEntity<ApiResponse<List<FileMetadataDTO>>> getBatchMetadata(
            @RequestBody List<Long> fileIds,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<FileMetadataDTO> metadata = metadataService.extractMetadataForMultipleFiles(fileIds, user);
            return ResponseEntity.ok(ApiResponse.success(metadata));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }
}