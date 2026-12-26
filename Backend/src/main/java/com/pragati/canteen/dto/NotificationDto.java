package com.pragati.canteen.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pragati.canteen.entity.Notification;
import com.pragati.canteen.enums.NotificationType;
import lombok.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Data transfer object for user notifications.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationDto {

    private static final DateTimeFormatter DISPLAY_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private Long id;
    private Long userId;
    private Long orderId;
    private String orderNumber;
    private String tokenNumber;
    private String title;
    private String message;
    private NotificationType notificationType;

    @JsonProperty("isRead")
    private boolean isRead;

    private LocalDateTime createdAt;
    private String formattedCreatedAt;
    private LocalDateTime readAt;

    public static NotificationDto fromEntity(Notification entity) {
        if (entity == null) {
            return null;
        }

        String formattedTime = entity.getCreatedAt() != null
                ? entity.getCreatedAt().format(DISPLAY_FORMAT)
                : null;

        return NotificationDto.builder()
                .id(entity.getId())
                .userId(entity.getUser() != null ? entity.getUser().getId() : null)
                .orderId(entity.getOrder() != null ? entity.getOrder().getId() : null)
                .orderNumber(entity.getOrder() != null ? entity.getOrder().getOrderNumber() : null)
                .tokenNumber(entity.getOrder() != null ? entity.getOrder().getTokenNumber() : null)
                .title(entity.getTitle())
                .message(entity.getMessage())
                .notificationType(entity.getNotificationType())
                .isRead(entity.isRead())
                .createdAt(entity.getCreatedAt())
                .formattedCreatedAt(formattedTime)
                .readAt(entity.getReadAt())
                .build();
    }
}

