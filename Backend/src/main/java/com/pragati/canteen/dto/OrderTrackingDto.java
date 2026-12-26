package com.pragati.canteen.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pragati.canteen.entity.Order;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Comprehensive tracking payload for Student and Faculty order tracking views,
 * combining order details, line items, digital ticket, live stage progression,
 * chronological status timeline, and polling metadata.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderTrackingDto {

    private static final DateTimeFormatter DISPLAY_FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private Long orderId;
    private String orderNumber;
    private String tokenNumber;
    private Long userId;
    private String userRegistrationId;
    private String userName;
    private String userRole;
    private LocalDateTime orderDate;
    private String formattedOrderDate;
    private OrderStatus orderStatus;
    private PaymentStatus paymentStatus;
    private String paymentMethod;
    private String razorpayOrderId;
    private String razorpayPaymentId;
    private BigDecimal subtotal;
    private BigDecimal tax;
    private BigDecimal totalAmount;
    private String currentStageDescription;
    private LocalDateTime lastUpdatedAt;
    private int recommendedPollingIntervalSeconds;
    private List<OrderItemDto> items;
    private OrderTicketDto digitalTicket;
    private List<OrderStatusHistoryDto> timeline;
    private List<TrackingStageDto> stageProgress;

    @JsonProperty("status")
    public String getStatus() {
        return orderStatus != null ? orderStatus.name() : null;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class TrackingStageDto {
        private OrderStatus stage;
        private String label;
        private String description;
        private boolean completed;
        private boolean current;
        private LocalDateTime reachedAt;
    }

    public static OrderTrackingDto from(Order order, List<OrderStatusHistoryDto> timeline) {
        String formattedDate = order.getOrderDate() != null
                ? order.getOrderDate().format(DISPLAY_FORMAT)
                : null;

        List<OrderItemDto> itemDtos = order.getItems() != null
                ? order.getItems().stream().map(OrderItemDto::fromEntity).collect(Collectors.toList())
                : new ArrayList<>();

        List<OrderStatusHistoryDto> safeTimeline = timeline != null ? timeline : new ArrayList<>();

        Map<OrderStatus, LocalDateTime> reachedTimestamps = new EnumMap<>(OrderStatus.class);
        for (OrderStatusHistoryDto entry : safeTimeline) {
            if (entry.getNewStatus() != null && !reachedTimestamps.containsKey(entry.getNewStatus())) {
                reachedTimestamps.put(entry.getNewStatus(), entry.getChangedAt());
            }
        }

        List<TrackingStageDto> stages = buildStageProgress(order.getOrderStatus(), reachedTimestamps);

        boolean terminal = order.getOrderStatus() == OrderStatus.COMPLETED ||
                order.getOrderStatus() == OrderStatus.CANCELLED ||
                order.getOrderStatus() == OrderStatus.PAYMENT_FAILED ||
                order.getOrderStatus() == OrderStatus.EXPIRED;

        return OrderTrackingDto.builder()
                .orderId(order.getId())
                .orderNumber(order.getOrderNumber())
                .tokenNumber(order.getTokenNumber())
                .userId(order.getUser() != null ? order.getUser().getId() : null)
                .userRegistrationId(order.getUser() != null ? order.getUser().getRegistrationId() : null)
                .userName(order.getUser() != null ? order.getUser().getFullName() : null)
                .userRole(order.getUser() != null && order.getUser().getRole() != null ? order.getUser().getRole().name() : null)
                .orderDate(order.getOrderDate())
                .formattedOrderDate(formattedDate)
                .orderStatus(order.getOrderStatus())
                .paymentStatus(order.getPaymentStatus())
                .paymentMethod(order.getPaymentMethod())
                .razorpayOrderId(order.getRazorpayOrderId())
                .razorpayPaymentId(order.getRazorpayPaymentId())
                .subtotal(order.getSubtotal())
                .tax(order.getTax())
                .totalAmount(order.getTotalAmount())
                .currentStageDescription(describeStatus(order.getOrderStatus()))
                .lastUpdatedAt(order.getUpdatedAt() != null ? order.getUpdatedAt() : order.getOrderDate())
                .recommendedPollingIntervalSeconds(terminal ? 0 : 5)
                .items(itemDtos)
                .digitalTicket(OrderTicketDto.fromEntity(order))
                .timeline(safeTimeline)
                .stageProgress(stages)
                .build();
    }

    private static List<TrackingStageDto> buildStageProgress(OrderStatus currentStatus, Map<OrderStatus, LocalDateTime> timestamps) {
        List<OrderStatus> coreFlow = List.of(
                OrderStatus.CONFIRMED,
                OrderStatus.PREPARING,
                OrderStatus.READY_FOR_PICKUP,
                OrderStatus.COMPLETED
        );

        int currentIdx = coreFlow.indexOf(currentStatus);
        List<TrackingStageDto> stages = new ArrayList<>();

        for (int i = 0; i < coreFlow.size(); i++) {
            OrderStatus stage = coreFlow.get(i);
            boolean isCurrent = currentIdx == i;
            boolean isCompleted = currentIdx > i || currentStatus == OrderStatus.COMPLETED;

            stages.add(TrackingStageDto.builder()
                    .stage(stage)
                    .label(stage.getDisplayName())
                    .description(describeStatus(stage))
                    .completed(isCompleted)
                    .current(isCurrent)
                    .reachedAt(timestamps.get(stage))
                    .build());
        }
        return stages;
    }

    private static String describeStatus(OrderStatus status) {
        if (status == null) {
            return "Unknown status";
        }
        return switch (status) {
            case PENDING_PAYMENT -> "Awaiting online payment confirmation.";
            case CONFIRMED -> "Payment verified & order confirmed. Queued for kitchen preparation.";
            case PREPARING -> "Canteen chef is actively preparing your fresh meal.";
            case READY_FOR_PICKUP -> "Your order is boxed and ready! Present your digital ticket at the counter.";
            case COMPLETED -> "Order verified and handed over. Thank you for dining with Pragati University Canteen!";
            case CANCELLED -> "This order has been cancelled.";
            case PAYMENT_FAILED -> "Payment could not be completed. Reserved stock has been released.";
            case EXPIRED -> "Checkout payment window expired before confirmation.";
        };
    }
}

