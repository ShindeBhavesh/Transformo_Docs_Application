package com.docconvert.service;

import com.docconvert.dto.NotificationDTOs.*;
import com.docconvert.entity.Notification;
import com.docconvert.entity.User;
import com.docconvert.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final EmailService emailService;

    @Transactional
    public void createNotification(User user, String type, String title, String message) {
        createNotification(user, type, title, message, null, null, null, null);
    }

    @Transactional
    public void createNotification(User user, String type, String title, String message,
                                   String actionUrl, String actionText, String icon, String color) {
        Notification notification = Notification.builder()
                .user(user)
                .type(type)
                .title(title)
                .message(message)
                .actionUrl(actionUrl)
                .actionText(actionText)
                .icon(icon != null ? icon : getDefaultIcon(type))
                .color(color != null ? color : getDefaultColor(type))
                .isRead(false)
                .build();

        notification = notificationRepository.save(notification);

        // Send real-time notification via WebSocket
        sendRealTimeNotification(user.getUsername(), mapToDTO(notification));
    }

    @Async
    public void sendRealTimeNotification(String username, NotificationDTO notification) {
        try {
            messagingTemplate.convertAndSendToUser(
                    username,
                    "/queue/notifications",
                    notification
            );
        } catch (Exception e) {
            log.warn("Failed to send WebSocket notification to {}: {}", username, e.getMessage());
        }
    }

    public NotificationListResponse getNotifications(User user, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Notification> notificationPage = notificationRepository.findByUserIdOrderByCreatedAtDesc(user.getId(), pageable);

        List<NotificationDTO> notifications = notificationPage.getContent().stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());

        long unreadCount = notificationRepository.countByUserIdAndIsReadFalse(user.getId());

        return NotificationListResponse.builder()
                .notifications(notifications)
                .unreadCount(unreadCount)
                .totalCount(notificationPage.getTotalElements())
                .currentPage(notificationPage.getNumber())
                .totalPages(notificationPage.getTotalPages())
                .build();
    }

    public List<NotificationDTO> getUnreadNotifications(User user) {
        return notificationRepository.findByUserIdAndIsReadFalseOrderByCreatedAtDesc(user.getId())
                .stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    public long getUnreadCount(User user) {
        return notificationRepository.countByUserIdAndIsReadFalse(user.getId());
    }

    @Transactional
    public void markAsRead(Long notificationId, User user) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new RuntimeException("Notification not found"));

        if (!notification.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        notificationRepository.markAsRead(notificationId, LocalDateTime.now());
    }

    @Transactional
    public void markAllAsRead(User user) {
        notificationRepository.markAllAsRead(user.getId(), LocalDateTime.now());
    }

    @Transactional
    public void markAsReadBatch(List<Long> notificationIds, User user) {
        // Verify ownership
        for (Long id : notificationIds) {
            Notification notification = notificationRepository.findById(id).orElse(null);
            if (notification != null && !notification.getUser().getId().equals(user.getId())) {
                throw new RuntimeException("Access denied");
            }
        }
        notificationRepository.markAsReadBatch(notificationIds, LocalDateTime.now());
    }

    @Transactional
    public void deleteNotification(Long notificationId, User user) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new RuntimeException("Notification not found"));

        if (!notification.getUser().getId().equals(user.getId())) {
            throw new RuntimeException("Access denied");
        }

        notificationRepository.delete(notification);
    }

    // Helper notification methods
    public void notifyConversionComplete(User user, String fileName, Long fileId) {
        createNotification(user, NotificationTypes.CONVERSION_COMPLETE,
                "Conversion Complete",
                "Your file '" + fileName + "' has been converted successfully.",
                "/files/" + fileId, "Download", "check-circle", "green");
    }

    public void notifyConversionFailed(User user, String fileName, String error) {
        createNotification(user, NotificationTypes.CONVERSION_FAILED,
                "Conversion Failed",
                "Failed to convert '" + fileName + "': " + error,
                null, null, "x-circle", "red");
    }

    public void notifyFileShared(User user, String sharerName, String fileName, String shareUrl) {
        createNotification(user, NotificationTypes.FILE_SHARED,
                "File Shared With You",
                sharerName + " shared '" + fileName + "' with you.",
                shareUrl, "View File", "share", "blue");
    }

    public void notifyShareAccessed(User user, String fileName) {
        createNotification(user, NotificationTypes.SHARE_ACCESSED,
                "Shared File Accessed",
                "Someone accessed your shared file '" + fileName + "'.",
                null, null, "eye", "gray");
    }

    public void notifyStorageWarning(User user, int usagePercent) {
        createNotification(user, NotificationTypes.STORAGE_WARNING,
                "Storage Warning",
                "You've used " + usagePercent + "% of your storage space.",
                "/settings/storage", "Manage Storage", "alert-triangle", "yellow");
    }

    public void notifyBatchComplete(User user, String batchId, int successCount, int totalFiles) {
        createNotification(user, NotificationTypes.BATCH_COMPLETE,
                "Batch Processing Complete",
                "Processed " + successCount + "/" + totalFiles + " files successfully.",
                "/conversions?batch=" + batchId, "View Results", "layers", "blue");
    }

    private NotificationDTO mapToDTO(Notification notification) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        return NotificationDTO.builder()
                .id(notification.getId())
                .type(notification.getType())
                .title(notification.getTitle())
                .message(notification.getMessage())
                .icon(notification.getIcon())
                .color(notification.getColor())
                .actionUrl(notification.getActionUrl())
                .actionText(notification.getActionText())
                .isRead(notification.getIsRead())
                .readAt(notification.getReadAt() != null ? notification.getReadAt().format(formatter) : null)
                .createdAt(notification.getCreatedAt().format(formatter))
                .build();
    }

    private String getDefaultIcon(String type) {
        return switch (type) {
            case NotificationTypes.CONVERSION_COMPLETE -> "check-circle";
            case NotificationTypes.CONVERSION_FAILED -> "x-circle";
            case NotificationTypes.FILE_SHARED -> "share";
            case NotificationTypes.STORAGE_WARNING, NotificationTypes.STORAGE_FULL -> "alert-triangle";
            case NotificationTypes.SECURITY_ALERT, NotificationTypes.NEW_LOGIN -> "shield";
            case NotificationTypes.TEAM_INVITE -> "users";
            default -> "bell";
        };
    }

    private String getDefaultColor(String type) {
        return switch (type) {
            case NotificationTypes.CONVERSION_COMPLETE, NotificationTypes.BATCH_COMPLETE -> "green";
            case NotificationTypes.CONVERSION_FAILED, NotificationTypes.STORAGE_FULL -> "red";
            case NotificationTypes.STORAGE_WARNING, NotificationTypes.SECURITY_ALERT -> "yellow";
            case NotificationTypes.FILE_SHARED, NotificationTypes.TEAM_INVITE -> "blue";
            default -> "gray";
        };
    }
}