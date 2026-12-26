package com.pragati.canteen.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pragati.canteen.entity.Order;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Lightweight DTO for checking real-time order payment state and checkout timer.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderPaymentStatusDto {

    private Long orderId;
    private String orderNumber;
    private OrderStatus orderStatus;
    private PaymentStatus paymentStatus;
    private BigDecimal totalAmount;
    private String razorpayOrderId;
    private String razorpayPaymentId;
    private LocalDateTime paymentExpiresAt;

    @JsonProperty("isExpired")
    private boolean isExpired;

    public static OrderPaymentStatusDto fromEntity(Order order) {
        if (order == null) {
            return null;
        }

        boolean expired = order.getOrderStatus() == OrderStatus.EXPIRED ||
                (order.getPaymentExpiresAt() != null && LocalDateTime.now().isAfter(order.getPaymentExpiresAt()) &&
                 order.getPaymentStatus() != PaymentStatus.SUCCESS);

        return OrderPaymentStatusDto.builder()
                .orderId(order.getId())
                .orderNumber(order.getOrderNumber())
                .orderStatus(order.getOrderStatus())
                .paymentStatus(order.getPaymentStatus())
                .totalAmount(order.getTotalAmount())
                .razorpayOrderId(order.getRazorpayOrderId())
                .razorpayPaymentId(order.getRazorpayPaymentId())
                .paymentExpiresAt(order.getPaymentExpiresAt())
                .isExpired(expired)
                .build();
    }
}
