package com.docconvert.controller;

import com.docconvert.dto.AnalyticsDTOs.*;
import com.docconvert.dto.FileDTOs.ApiResponse;
import com.docconvert.entity.User;
import com.docconvert.service.AnalyticsService;
import com.docconvert.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "Analytics", description = "Usage analytics and reports endpoints")
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final UserService userService;

    @GetMapping("/dashboard")
    @Operation(summary = "Get dashboard", description = "Returns comprehensive usage dashboard")
    public ResponseEntity<ApiResponse<UsageDashboard>> getDashboard(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            UsageDashboard dashboard = analyticsService.getDashboard(user);
            return ResponseEntity.ok(ApiResponse.success(dashboard));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @GetMapping("/storage")
    @Operation(summary = "Get storage analytics", description = "Returns storage usage analytics")
    public ResponseEntity<ApiResponse<StorageAnalytics>> getStorageAnalytics(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            StorageAnalytics analytics = analyticsService.getStorageAnalytics(user);
            return ResponseEntity.ok(ApiResponse.success(analytics));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @GetMapping("/conversions")
    @Operation(summary = "Get conversion analytics", description = "Returns conversion statistics")
    public ResponseEntity<ApiResponse<ConversionAnalytics>> getConversionAnalytics(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            ConversionAnalytics analytics = analyticsService.getConversionAnalytics(user);
            return ResponseEntity.ok(ApiResponse.success(analytics));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @GetMapping("/files")
    @Operation(summary = "Get file analytics", description = "Returns file statistics")
    public ResponseEntity<ApiResponse<FileAnalytics>> getFileAnalytics(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            FileAnalytics analytics = analyticsService.getFileAnalytics(user);
            return ResponseEntity.ok(ApiResponse.success(analytics));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @GetMapping("/activity")
    @Operation(summary = "Get activity log", description = "Returns user activity log")
    public ResponseEntity<ApiResponse<ActivityLogResponse>> getActivityLog(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            ActivityLogResponse log = analyticsService.getActivityLog(user, page, size);
            return ResponseEntity.ok(ApiResponse.success(log));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }
}