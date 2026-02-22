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
@RequestMapping("/api/tags")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "Tags", description = "File tagging endpoints")
public class TagController {

    private final FileStorageService fileStorageService;
    private final UserService userService;

    @PostMapping
    @Operation(summary = "Create tag", description = "Creates a new tag")
    public ResponseEntity<ApiResponse<TagDTO>> createTag(
            @RequestBody CreateTagRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            TagDTO tag = fileStorageService.createTag(user, request);
            return ResponseEntity.ok(ApiResponse.success("Tag created", tag));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @GetMapping
    @Operation(summary = "Get tags", description = "Returns list of user's tags")
    public ResponseEntity<ApiResponse<List<TagDTO>>> getTags(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<TagDTO> tags = fileStorageService.getTags(user);
            return ResponseEntity.ok(ApiResponse.success(tags));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @PostMapping("/file/{fileId}/tag/{tagId}")
    @Operation(summary = "Add tag to file", description = "Adds a tag to a file")
    public ResponseEntity<ApiResponse<Void>> addTagToFile(
            @PathVariable Long fileId,
            @PathVariable Long tagId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            fileStorageService.addTagToFile(fileId, tagId, user);
            return ResponseEntity.ok(ApiResponse.success("Tag added", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @DeleteMapping("/file/{fileId}/tag/{tagId}")
    @Operation(summary = "Remove tag from file", description = "Removes a tag from a file")
    public ResponseEntity<ApiResponse<Void>> removeTagFromFile(
            @PathVariable Long fileId,
            @PathVariable Long tagId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            fileStorageService.removeTagFromFile(fileId, tagId, user);
            return ResponseEntity.ok(ApiResponse.success("Tag removed", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }
}