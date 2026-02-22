package com.docconvert.controller;

import com.docconvert.dto.FileDTOs.FileResponse;
import com.docconvert.service.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/share")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "Sharing", description = "Public file sharing endpoints")
public class ShareController {

    private final FileStorageService fileStorageService;

    @GetMapping("/public/{shareToken}")
    @Operation(summary = "Download shared file", description = "Downloads a publicly shared file")
    public ResponseEntity<Resource> downloadSharedFile(
            @PathVariable String shareToken,
            @RequestParam(required = false) String password) {
        try {
            Resource resource = fileStorageService.loadSharedFile(shareToken, password);
            String fileName = fileStorageService.getSharedFileName(shareToken);

            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                    .body(resource);
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/public/{shareToken}/info")
    @Operation(summary = "Get shared file info", description = "Returns information about a shared file")
    public ResponseEntity<?> getSharedFileInfo(@PathVariable String shareToken) {
        try {
            FileResponse fileInfo = fileStorageService.getSharedFileInfo(shareToken);
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "data", fileInfo
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", e.getMessage()
            ));
        }
    }

    @PostMapping("/public/{shareToken}/verify-password")
    @Operation(summary = "Verify share password", description = "Verifies password for password-protected share")
    public ResponseEntity<?> verifyPassword(
            @PathVariable String shareToken,
            @RequestBody Map<String, String> body) {
        try {
            String password = body.get("password");
            // This will throw if password is wrong
            fileStorageService.loadSharedFile(shareToken, password);
            return ResponseEntity.ok(Map.of("success", true, "message", "Password correct"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
        }
    }
}