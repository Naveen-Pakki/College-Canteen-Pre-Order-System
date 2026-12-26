package com.pragati.canteen.dto;

import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import lombok.*;

import java.math.BigDecimal;

/**
 * Result payload returned to client after cryptographic signature verification
 * and real-time payment capture status confirmation.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentVerificationResponse {

    private boolean success;
    private String message;
    private Long orderId;
    private String orderNumber;
    private String tokenNumber;
    private String razorpayOrderId;
    private String razorpayPaymentId;
    private BigDecimal amount;
    private OrderStatus orderStatus;
    private PaymentStatus paymentStatus;

    public String getPaymentId() {
        return razorpayPaymentId;
    }
}
