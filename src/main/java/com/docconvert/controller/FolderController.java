package com.docconvert.controller;

import com.docconvert.dto.FileDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.service.FileStorageService;
import com.docconvert.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/folders")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "Folders", description = "Folder management endpoints")
public class FolderController {

    private final FileStorageService fileStorageService;
    private final UserService userService;

    @PostMapping
    @Operation(summary = "Create folder", description = "Creates a new folder")
    public ResponseEntity<ApiResponse<FolderDTO>> createFolder(
            @RequestBody CreateFolderRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            FolderDTO folder = fileStorageService.createFolder(user, request);
            return ResponseEntity.ok(ApiResponse.success("Folder created", folder));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @GetMapping
    @Operation(summary = "Get folders", description = "Returns list of folders")
    public ResponseEntity<ApiResponse<List<FolderDTO>>> getFolders(
            @RequestParam(required = false) Long parentId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<FolderDTO> folders = fileStorageService.getFolders(user, parentId);
            return ResponseEntity.ok(ApiResponse.success(folders));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @DeleteMapping("/{folderId}")
    @Operation(summary = "Delete folder", description = "Deletes a folder and its contents")
    public ResponseEntity<ApiResponse<Void>> deleteFolder(
            @PathVariable Long folderId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            fileStorageService.deleteFolder(folderId, user);
            return ResponseEntity.ok(ApiResponse.success("Folder deleted", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }
}