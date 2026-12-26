package com.pragati.canteen.dto;

import com.pragati.canteen.entity.Payment;
import com.pragati.canteen.enums.PaymentStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Data transfer object representing a payment record.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentDto {

    private Long id;
    private Long orderId;
    private String orderNumber;
    private String razorpayOrderId;
    private String razorpayPaymentId;
    private BigDecimal amount;
    private String currency;
    private PaymentStatus paymentStatus;
    private String paymentMethod;
    private boolean signatureVerified;
    private String failureReason;
    private LocalDateTime capturedAt;
    private LocalDateTime createdAt;

    public static PaymentDto fromEntity(Payment payment) {
        if (payment == null) {
            return null;
        }

        return PaymentDto.builder()
                .id(payment.getId())
                .orderId(payment.getOrder() != null ? payment.getOrder().getId() : null)
                .orderNumber(payment.getOrder() != null ? payment.getOrder().getOrderNumber() : null)
                .razorpayOrderId(payment.getRazorpayOrderId())
                .razorpayPaymentId(payment.getRazorpayPaymentId())
                .amount(payment.getAmount())
                .currency(payment.getCurrency())
                .paymentStatus(payment.getPaymentStatus())
                .paymentMethod(payment.getPaymentMethod())
                .signatureVerified(payment.isSignatureVerified())
                .failureReason(payment.getFailureReason())
                .capturedAt(payment.getCapturedAt())
                .createdAt(payment.getCreatedAt())
                .build();
    }
}

