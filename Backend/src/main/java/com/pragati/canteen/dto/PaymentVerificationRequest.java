package com.pragati.canteen.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * Payload sent by client after completing the Razorpay payment modal,
 * supplying the payment signature for server-side verification.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentVerificationRequest {

    @NotNull(message = "Internal order ID is required.")
    @JsonAlias({"orderId", "order_id"})
    private Long internalOrderId;

    @NotBlank(message = "Razorpay order ID is required.")
    @JsonAlias({"razorpay_order_id", "orderId"})
    private String razorpayOrderId;

    @NotBlank(message = "Razorpay payment ID is required.")
    @JsonAlias({"razorpay_payment_id", "paymentId"})
    private String razorpayPaymentId;

    @NotBlank(message = "Razorpay payment signature is required.")
    @JsonAlias({"razorpay_signature", "signature"})
    private String razorpaySignature;
}

