package com.pragati.canteen.dto;

import com.pragati.canteen.entity.OrderStatusHistory;
import com.pragati.canteen.enums.OrderStatus;
import lombok.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Data transfer object representing a single immutable transition
 * in an order's lifecycle timeline.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderStatusHistoryDto {

    private static final DateTimeFormatter DISPLAY_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm:ss a");

    private Long id;
    private Long orderId;
    private String orderNumber;
    private OrderStatus previousStatus;
    private OrderStatus newStatus;
    private String changedBy;
    private String changedByRole;
    private LocalDateTime changedAt;
    private String formattedChangedAt;
    private String remarks;

    public static OrderStatusHistoryDto fromEntity(OrderStatusHistory entity) {
        if (entity == null) {
            return null;
        }

        String formattedTime = entity.getChangedAt() != null
                ? entity.getChangedAt().format(DISPLAY_FORMAT)
                : null;

        return OrderStatusHistoryDto.builder()
                .id(entity.getId())
                .orderId(entity.getOrder() != null ? entity.getOrder().getId() : null)
                .orderNumber(entity.getOrder() != null ? entity.getOrder().getOrderNumber() : null)
                .previousStatus(entity.getPreviousStatus())
                .newStatus(entity.getNewStatus())
                .changedBy(entity.getChangedBy())
                .changedByRole(entity.getChangedByRole())
                .changedAt(entity.getChangedAt())
                .formattedChangedAt(formattedTime)
                .remarks(entity.getRemarks())
                .build();
    }
}

