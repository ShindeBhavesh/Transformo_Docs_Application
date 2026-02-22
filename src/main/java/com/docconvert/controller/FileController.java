package com.docconvert.controller;

import com.docconvert.dto.FileDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.entity.UserFile;
import com.docconvert.service.FileStorageService;
import com.docconvert.service.MetadataService;
import com.docconvert.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "Files", description = "File upload, download, and management endpoints")
public class FileController {

    private final FileStorageService fileStorageService;
    private final MetadataService metadataService;
    private final UserService userService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a file", description = "Uploads a single file to the server")
    public ResponseEntity<ApiResponse<FileUploadResponse>> uploadFile(
            @Parameter(description = "File to upload", required = true)
            @RequestParam("file") MultipartFile file,
            @Parameter(description = "Folder ID to upload to (optional)")
            @RequestParam(value = "folderId", required = false) Long folderId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UserFile userFile = fileStorageService.storeFile(file, user, folderId);

            FileMetadataDTO metadata = metadataService.extractMetadata(userFile);

            FileUploadResponse response = FileUploadResponse.builder()
                    .id(userFile.getId())
                    .fileName(userFile.getFileName())
                    .originalName(userFile.getOriginalName())
                    .fileSize(userFile.getFileSize())
                    .fileType(userFile.getFileType())
                    .thumbnailUrl(userFile.getThumbnailUrl())
                    .uploadedAt(userFile.getUploadedAt().toString())
                    .metadata(metadata)
                    .build();

            return ResponseEntity.ok(ApiResponse.success("File uploaded successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to upload file: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/upload-multiple", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload multiple files", description = "Uploads multiple files at once")
    public ResponseEntity<ApiResponse<List<FileUploadResponse>>> uploadMultipleFiles(
            @RequestParam("files") MultipartFile[] files,
            @RequestParam(value = "folderId", required = false) Long folderId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<FileUploadResponse> responses = new java.util.ArrayList<>();

            for (MultipartFile file : files) {
                UserFile userFile = fileStorageService.storeFile(file, user, folderId);
                responses.add(FileUploadResponse.builder()
                        .id(userFile.getId())
                        .fileName(userFile.getFileName())
                        .originalName(userFile.getOriginalName())
                        .fileSize(userFile.getFileSize())
                        .fileType(userFile.getFileType())
                        .thumbnailUrl(userFile.getThumbnailUrl())
                        .uploadedAt(userFile.getUploadedAt().toString())
                        .build());
            }

            return ResponseEntity.ok(ApiResponse.success("Files uploaded successfully", responses));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to upload files: " + e.getMessage()));
        }
    }

    @GetMapping
    @Operation(summary = "Get user files", description = "Returns list of all user files")
    public ResponseEntity<ApiResponse<List<FileResponse>>> getUserFiles(
            @RequestParam(value = "folderId", required = false) Long folderId,
            Authentication authentication) {
        User user = userService.getUserByUsername(authentication.getName());
        List<FileResponse> files;

        if (folderId != null) {
            files = fileStorageService.getFilesInFolder(user, folderId);
        } else {
            files = fileStorageService.getUserFiles(user);
        }

        return ResponseEntity.ok(ApiResponse.success(files));
    }

    @GetMapping("/paged")
    @Operation(summary = "Get user files (paginated)", description = "Returns paginated list of user files")
    public ResponseEntity<ApiResponse<Page<FileResponse>>> getUserFilesPaged(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        User user = userService.getUserByUsername(authentication.getName());
        Page<FileResponse> files = fileStorageService.getUserFilesPaged(user, PageRequest.of(page, size));
        return ResponseEntity.ok(ApiResponse.success(files));
    }

    @GetMapping("/favorites")
    @Operation(summary = "Get favorite files", description = "Returns list of favorite files")
    public ResponseEntity<ApiResponse<List<FileResponse>>> getFavoriteFiles(Authentication authentication) {
        User user = userService.getUserByUsername(authentication.getName());
        List<FileResponse> files = fileStorageService.getFavoriteFiles(user);
        return ResponseEntity.ok(ApiResponse.success(files));
    }

    @GetMapping("/recent")
    @Operation(summary = "Get recent files", description = "Returns recently accessed files")
    public ResponseEntity<ApiResponse<List<FileResponse>>> getRecentFiles(
            @RequestParam(defaultValue = "10") int limit,
            Authentication authentication) {
        User user = userService.getUserByUsername(authentication.getName());
        List<FileResponse> files = fileStorageService.getRecentFiles(user, limit);
        return ResponseEntity.ok(ApiResponse.success(files));
    }

    @GetMapping("/trash")
    @Operation(summary = "Get deleted files", description = "Returns files in trash")
    public ResponseEntity<ApiResponse<List<FileResponse>>> getDeletedFiles(Authentication authentication) {
        User user = userService.getUserByUsername(authentication.getName());
        List<FileResponse> files = fileStorageService.getDeletedFiles(user);
        return ResponseEntity.ok(ApiResponse.success(files));
    }

    @PostMapping("/search")
    @Operation(summary = "Search files", description = "Searches files by various criteria")
    public ResponseEntity<ApiResponse<SearchResponse>> searchFiles(
            @RequestBody SearchRequest request,
            Authentication authentication) {
        User user = userService.getUserByUsername(authentication.getName());
        SearchResponse response = fileStorageService.searchFiles(user, request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/download/{fileId}")
    @Operation(summary = "Download file", description = "Downloads a file by ID")
    public ResponseEntity<Resource> downloadFile(
            @PathVariable Long fileId,
            Authentication authentication) {
        User user = userService.getUserByUsername(authentication.getName());
        UserFile userFile = fileStorageService.getFileById(fileId);

        if (!userFile.getUser().getId().equals(user.getId())) {
            return ResponseEntity.status(403).build();
        }

        Resource resource = fileStorageService.loadFileAsResource(fileId, user);

        String contentType = userFile.getMimeType() != null ? userFile.getMimeType() : "application/octet-stream";

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + userFile.getOriginalName() + "\"")
                .body(resource);
    }

    @GetMapping("/thumbnail/{fileName}")
    @Operation(summary = "Get thumbnail", description = "Returns thumbnail image for a file")
    public ResponseEntity<Resource> getThumbnail(@PathVariable String fileName) {
        try {
            Resource resource = fileStorageService.loadThumbnail(fileName);
            return ResponseEntity.ok()
                    .contentType(MediaType.IMAGE_PNG)
                    .body(resource);
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/download-zip")
    @Operation(summary = "Download multiple files as ZIP", description = "Downloads multiple files as a ZIP archive")
    public ResponseEntity<byte[]> downloadAsZip(
            @RequestBody List<Long> fileIds,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            byte[] zipData = fileStorageService.createZipArchive(fileIds, user);

            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"files_" + System.currentTimeMillis() + ".zip\"")
                    .body(zipData);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }

    @DeleteMapping("/{fileId}")
    @Operation(summary = "Delete file", description = "Moves a file to trash")
    public ResponseEntity<ApiResponse<Void>> deleteFile(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            fileStorageService.deleteFile(fileId, user);
            return ResponseEntity.ok(ApiResponse.success("File moved to trash", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to delete file: " + e.getMessage()));
        }
    }

    @DeleteMapping("/{fileId}/permanent")
    @Operation(summary = "Permanently delete file", description = "Permanently deletes a file")
    public ResponseEntity<ApiResponse<Void>> permanentlyDeleteFile(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            fileStorageService.permanentlyDeleteFile(fileId, user);
            return ResponseEntity.ok(ApiResponse.success("File permanently deleted", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to delete file: " + e.getMessage()));
        }
    }

    @PostMapping("/{fileId}/restore")
    @Operation(summary = "Restore file", description = "Restores a file from trash")
    public ResponseEntity<ApiResponse<Void>> restoreFile(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            fileStorageService.restoreFile(fileId, user);
            return ResponseEntity.ok(ApiResponse.success("File restored", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to restore file: " + e.getMessage()));
        }
    }

    @DeleteMapping("/trash/empty")
    @Operation(summary = "Empty trash", description = "Permanently deletes all files in trash")
    public ResponseEntity<ApiResponse<Void>> emptyTrash(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            fileStorageService.emptyTrash(user);
            return ResponseEntity.ok(ApiResponse.success("Trash emptied", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to empty trash: " + e.getMessage()));
        }
    }

    @PostMapping("/{fileId}/favorite")
    @Operation(summary = "Toggle favorite", description = "Toggles favorite status of a file")
    public ResponseEntity<ApiResponse<Void>> toggleFavorite(
            @PathVariable Long fileId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            fileStorageService.toggleFavorite(fileId, user);
            return ResponseEntity.ok(ApiResponse.success("Favorite status updated", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to update favorite: " + e.getMessage()));
        }
    }

    @PostMapping("/{fileId}/move")
    @Operation(summary = "Move file", description = "Moves a file to a different folder")
    public ResponseEntity<ApiResponse<Void>> moveFile(
            @PathVariable Long fileId,
            @RequestParam(required = false) Long folderId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            fileStorageService.moveToFolder(fileId, folderId, user);
            return ResponseEntity.ok(ApiResponse.success("File moved", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to move file: " + e.getMessage()));
        }
    }

    @PostMapping("/share")
    @Operation(summary = "Share file", description = "Creates a public share link for a file")
    public ResponseEntity<ApiResponse<ShareResponse>> shareFile(
            @RequestBody ShareRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            String baseUrl = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
            ShareResponse response = fileStorageService.shareFile(request.getFileId(), user, request, baseUrl);
            return ResponseEntity.ok(ApiResponse.success("File shared successfully", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to share file: " + e.getMessage()));
        }
    }

    @GetMapping("/shares")
    @Operation(summary = "Get shared links", description = "Returns list of shared links created by user")
    public ResponseEntity<ApiResponse<List<ShareResponse>>> getSharedLinks(Authentication authentication) {
        User user = userService.getUserByUsername(authentication.getName());
        List<ShareResponse> shares = fileStorageService.getSharedLinks(user);
        return ResponseEntity.ok(ApiResponse.success(shares));
    }

    @DeleteMapping("/shares/{shareId}")
    @Operation(summary = "Revoke share link", description = "Revokes a shared link")
    public ResponseEntity<ApiResponse<Void>> revokeShareLink(
            @PathVariable Long shareId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            fileStorageService.revokeShareLink(shareId, user);
            return ResponseEntity.ok(ApiResponse.success("Share link revoked", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to revoke share: " + e.getMessage()));
        }
    }

    @GetMapping("/stats")
    @Operation(summary = "Get storage stats", description = "Returns storage usage statistics")
    public ResponseEntity<ApiResponse<DashboardStats>> getStats(Authentication authentication) {
        User user = userService.getUserByUsername(authentication.getName());
        DashboardStats stats = fileStorageService.getDashboardStats(user);
        return ResponseEntity.ok(ApiResponse.success(stats));
    }
}