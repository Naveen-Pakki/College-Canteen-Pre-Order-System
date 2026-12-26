package com.pragati.canteen.dto;

import lombok.*;

import java.math.BigDecimal;

/**
 * Information payload returned to frontend for initializing Razorpay Standard Checkout modal.
 * Strictly exposes the public Key ID; secret keys are never returned.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RazorpayOrderResponse {

    /**
     * Public Key ID (e.g. rzp_test_...).
     */
    private String keyId;

    /**
     * Internal Canteen Order Database ID.
     */
    private Long orderId;

    /**
     * Unique campus order reference (e.g. PU-2026-001042).
     */
    private String orderNumber;

    /**
     * Razorpay Order ID (e.g. order_EKwxwAgItmmXdp).
     */
    private String razorpayOrderId;

    /**
     * Exact payment amount converted to paise (1 INR = 100 paise).
     */
    private Long amountInPaise;

    /**
     * Payment amount in INR (standard currency format).
     */
    private BigDecimal amount;

    /**
     * Currency code (always "INR" for campus canteen operations).
     */
    private String currency;

    /**
     * Pre-fill customer details for Razorpay modal.
     */
    private String userEmail;
    private String userName;
    private String userPhone;
}

