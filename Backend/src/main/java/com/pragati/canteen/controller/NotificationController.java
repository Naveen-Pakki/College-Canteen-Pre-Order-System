package com.pragati.canteen.controller;

import com.pragati.canteen.dto.ApiResponse;
import com.pragati.canteen.dto.NotificationDto;
import com.pragati.canteen.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * REST Controller for authenticated user notifications.
 * Enforces strict user isolation via JWT security context.
 */
@Slf4j
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
public class NotificationController {

    private final NotificationService notificationService;

    /**
     * Retrieves all notifications belonging to the authenticated caller, newest first.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<List<NotificationDto>>> getMyNotifications() {
        List<NotificationDto> notifications = notificationService.getUserNotifications();
        return ResponseEntity.ok(ApiResponse.success("Notifications fetched successfully.", notifications));
    }

    /**
     * Retrieves only unread notifications for the authenticated caller.
     */
    @GetMapping("/unread")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> getUnreadNotifications() {
        List<NotificationDto> unread = notificationService.getUnreadNotifications();
        return ResponseEntity.ok(ApiResponse.success("Unread notifications fetched successfully.", unread));
    }

    /**
     * Lightweight endpoint returning the unread notification count for UI badge polling.
     */
    @GetMapping("/unread-count")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getUnreadCount() {
        long count = notificationService.getUnreadCount();
        return ResponseEntity.ok(ApiResponse.success("Unread notification count retrieved.", Map.of("unreadCount", count)));
    }

    /**
     * Marks a specific notification as read, enforcing ownership verification.
     */
    @PatchMapping("/{id}/read")
    public ResponseEntity<ApiResponse<NotificationDto>> markAsRead(@PathVariable Long id) {
        NotificationDto updated = notificationService.markAsRead(id);
        return ResponseEntity.ok(ApiResponse.success("Notification marked as read.", updated));
    }

    /**
     * Marks all unread notifications for the authenticated user as read.
     */
    @PatchMapping("/read-all")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> markAllAsRead() {
        int updatedCount = notificationService.markAllAsRead();
        return ResponseEntity.ok(ApiResponse.success(
                updatedCount + " notification(s) marked as read.",
                Map.of("updatedCount", updatedCount)
        ));
    }
}

