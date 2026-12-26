package com.pragati.canteen.controller;

import com.pragati.canteen.dto.*;
import com.pragati.canteen.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller for Razorpay cashless payment lifecycle operations:
 * Order creation, signature verification, payment lookup, and webhooks.
 */
@Slf4j
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    /**
     * Returns non-sensitive payment mode flags (Demo Payment vs Razorpay enabled).
     */
    @GetMapping("/config")
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<PaymentConfigResponse>> getPaymentConfig() {
        PaymentConfigResponse config = paymentService.getPaymentConfig();
        return ResponseEntity.ok(ApiResponse.success("Payment configuration retrieved.", config));
    }

    /**
     * Temporary Demo Checkout Payment endpoint: confirms or fails an order authoritatively
     * on the backend without contacting Razorpay APIs or exposing secrets.
     */
    @PostMapping("/demo")
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<PaymentVerificationResponse>> processDemoPayment(
            @Valid @RequestBody DemoPaymentRequest request
    ) {
        PaymentVerificationResponse response = paymentService.processDemoPayment(request);
        return ResponseEntity.ok(ApiResponse.success(response.getMessage(), response));
    }

    /**
     * Step 1: Initiates a Razorpay Checkout order.
     */
    @PostMapping({"/create-order", "/razorpay/create-order"})
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<RazorpayOrderResponse>> createRazorpayOrder(
            @Valid @RequestBody RazorpayOrderCreationRequest request
    ) {
        RazorpayOrderResponse response = paymentService.createRazorpayOrder(request);
        return ResponseEntity.ok(ApiResponse.success("Razorpay order initiated successfully.", response));
    }

    /**
     * Step 2: Cryptographically verifies the payment signature and capture status.
     */
    @PostMapping({"/verify", "/razorpay/verify"})
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<PaymentVerificationResponse>> verifyPayment(
            @Valid @RequestBody PaymentVerificationRequest request
    ) {
        PaymentVerificationResponse response = paymentService.verifyPayment(request);
        return ResponseEntity.ok(ApiResponse.success(response.getMessage(), response));
    }

    /**
     * Retrieves an individual payment record by ID.
     */
    @GetMapping("/{paymentId}")
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<PaymentDto>> getPaymentById(@PathVariable Long paymentId) {
        PaymentDto payment = paymentService.getPaymentById(paymentId);
        return ResponseEntity.ok(ApiResponse.success("Payment record retrieved successfully.", payment));
    }

    /**
     * Retrieves payment by Razorpay payment ID.
     */
    @GetMapping("/rzp/{razorpayPaymentId}")
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<PaymentDto>> getPaymentByRazorpayPaymentId(@PathVariable String razorpayPaymentId) {
        PaymentDto payment = paymentService.getPaymentByRazorpayPaymentId(razorpayPaymentId);
        return ResponseEntity.ok(ApiResponse.success("Payment record retrieved successfully.", payment));
    }

    /**
     * Retrieves real-time payment status and countdown expiry for an order.
     */
    @GetMapping("/orders/{orderId}/status")
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderPaymentStatusDto>> getOrderPaymentStatus(@PathVariable Long orderId) {
        OrderPaymentStatusDto status = paymentService.getOrderPaymentStatus(orderId);
        return ResponseEntity.ok(ApiResponse.success("Order payment status retrieved successfully.", status));
    }

    /**
     * Retrieves all payment attempts for an order.
     */
    @GetMapping("/order/{orderId}")
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<List<PaymentDto>>> getPaymentsByOrderId(@PathVariable Long orderId) {
        List<PaymentDto> payments = paymentService.getPaymentsByOrderId(orderId);
        return ResponseEntity.ok(ApiResponse.success("Order payment history retrieved successfully.", payments));
    }

    /**
     * Asynchronous Webhook Endpoint from Razorpay servers.
     * Authenticated via HMAC-SHA256 signature in X-Razorpay-Signature header.
     * Does NOT require JWT authentication.
     */
    @PostMapping("/webhook")
    public ResponseEntity<ApiResponse<String>> handleWebhook(
            @RequestBody String rawPayload,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventIdHeader
    ) {
        log.info("Received Razorpay webhook notification");
        String result = paymentService.processWebhook(rawPayload, signature, eventIdHeader);
        return ResponseEntity.ok(ApiResponse.success(result, result));
    }
}

