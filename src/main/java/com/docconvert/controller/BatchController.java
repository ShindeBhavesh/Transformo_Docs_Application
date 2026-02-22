package com.docconvert.controller;

import com.docconvert.dto.FileDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.service.BatchService;
import com.docconvert.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/batch")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "Batch", description = "Batch processing endpoints")
public class BatchController {

    private final BatchService batchService;
    private final UserService userService;

    @PostMapping("/convert")
    @Operation(summary = "Start batch conversion", description = "Starts processing multiple files with same conversion")
    public ResponseEntity<ApiResponse<BatchConversionResponse>> startBatchConversion(
            @RequestBody BatchConversionRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            BatchConversionResponse response = batchService.startBatchConversion(user, request);
            return ResponseEntity.ok(ApiResponse.success("Batch conversion started", response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to start batch: " + e.getMessage()));
        }
    }

    @GetMapping("/status/{batchId}")
    @Operation(summary = "Get batch status", description = "Returns status of a batch conversion")
    public ResponseEntity<ApiResponse<BatchConversionResponse>> getBatchStatus(
            @PathVariable String batchId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            BatchConversionResponse response = batchService.getBatchStatus(batchId, user);
            return ResponseEntity.ok(ApiResponse.success(response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to get status: " + e.getMessage()));
        }
    }

    @DeleteMapping("/{batchId}")
    @Operation(summary = "Cancel batch", description = "Cancels pending items in a batch")
    public ResponseEntity<ApiResponse<Void>> cancelBatch(
            @PathVariable String batchId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            batchService.cancelBatch(batchId, user);
            return ResponseEntity.ok(ApiResponse.success("Batch cancelled", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to cancel batch: " + e.getMessage()));
        }
    }

    @GetMapping("/queue")
    @Operation(summary = "Get queued tasks", description = "Returns list of queued conversion tasks")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getQueuedTasks(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<Map<String, Object>> tasks = batchService.getQueuedTasks(user);
            return ResponseEntity.ok(ApiResponse.success(tasks));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to get queue: " + e.getMessage()));
        }
    }

    @DeleteMapping("/queue/{taskId}")
    @Operation(summary = "Cancel queued task", description = "Cancels a specific queued task")
    public ResponseEntity<ApiResponse<Void>> cancelQueuedTask(
            @PathVariable Long taskId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            batchService.cancelQueuedTask(taskId, user);
            return ResponseEntity.ok(ApiResponse.success("Task cancelled", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to cancel task: " + e.getMessage()));
        }
    }

    @PostMapping("/schedule")
    @Operation(summary = "Schedule conversion", description = "Schedules a conversion for later execution")
    public ResponseEntity<ApiResponse<Map<String, Object>>> scheduleConversion(
            @RequestParam Long fileId,
            @RequestParam String conversionType,
            @RequestParam String scheduledAt,
            @RequestBody(required = false) Map<String, Object> options,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            LocalDateTime scheduled = LocalDateTime.parse(scheduledAt);
            Map<String, Object> result = batchService.scheduleConversion(user, fileId, conversionType, scheduled, options);
            return ResponseEntity.ok(ApiResponse.success("Conversion scheduled", result));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Failed to schedule: " + e.getMessage()));
        }
    }
}