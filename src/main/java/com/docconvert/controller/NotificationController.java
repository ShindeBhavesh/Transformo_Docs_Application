package com.docconvert.controller;

import com.docconvert.dto.FileDTOs.ApiResponse;
import com.docconvert.dto.NotificationDTOs.*;
import com.docconvert.entity.User;
import com.docconvert.service.NotificationService;
import com.docconvert.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
@Tag(name = "Notifications", description = "User notification endpoints")
public class NotificationController {

    private final NotificationService notificationService;
    private final UserService userService;

    @GetMapping
    @Operation(summary = "Get notifications", description = "Returns paginated list of notifications")
    public ResponseEntity<ApiResponse<NotificationListResponse>> getNotifications(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            NotificationListResponse response = notificationService.getNotifications(user, page, size);
            return ResponseEntity.ok(ApiResponse.success(response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @GetMapping("/unread")
    @Operation(summary = "Get unread notifications", description = "Returns list of unread notifications")
    public ResponseEntity<ApiResponse<List<NotificationDTO>>> getUnreadNotifications(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            List<NotificationDTO> notifications = notificationService.getUnreadNotifications(user);
            return ResponseEntity.ok(ApiResponse.success(notifications));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @GetMapping("/unread/count")
    @Operation(summary = "Get unread count", description = "Returns count of unread notifications")
    public ResponseEntity<ApiResponse<Long>> getUnreadCount(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            long count = notificationService.getUnreadCount(user);
            return ResponseEntity.ok(ApiResponse.success(count));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @PostMapping("/{notificationId}/read")
    @Operation(summary = "Mark as read", description = "Marks a notification as read")
    public ResponseEntity<ApiResponse<Void>> markAsRead(
            @PathVariable Long notificationId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            notificationService.markAsRead(notificationId, user);
            return ResponseEntity.ok(ApiResponse.success("Marked as read", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @PostMapping("/read-all")
    @Operation(summary = "Mark all as read", description = "Marks all notifications as read")
    public ResponseEntity<ApiResponse<Void>> markAllAsRead(Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            notificationService.markAllAsRead(user);
            return ResponseEntity.ok(ApiResponse.success("All marked as read", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @PostMapping("/read-batch")
    @Operation(summary = "Mark batch as read", description = "Marks multiple notifications as read")
    public ResponseEntity<ApiResponse<Void>> markBatchAsRead(
            @RequestBody MarkReadRequest request,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            notificationService.markAsReadBatch(request.getNotificationIds(), user);
            return ResponseEntity.ok(ApiResponse.success("Notifications marked as read", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @DeleteMapping("/{notificationId}")
    @Operation(summary = "Delete notification", description = "Deletes a notification")
    public ResponseEntity<ApiResponse<Void>> deleteNotification(
            @PathVariable Long notificationId,
            Authentication authentication) {
        try {
            User user = userService.getUserByUsername(authentication.getName());
            notificationService.deleteNotification(notificationId, user);
            return ResponseEntity.ok(ApiResponse.success("Notification deleted", null));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }
}