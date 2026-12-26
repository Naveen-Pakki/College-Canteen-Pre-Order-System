package com.pragati.canteen.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;

/**
 * Request payload for processing a temporary Demo Checkout payment
 * through the authoritative Spring Boot backend.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DemoPaymentRequest {

    @NotNull(message = "Order ID is required for demo payment.")
    private Long orderId;

    /**
     * Simulated payment outcome: "SUCCESS" (default) or "FAILED".
     */
    @Size(max = 20, message = "Outcome must not exceed 20 characters")
    @Builder.Default
    private String outcome = "SUCCESS";

    @Size(max = 64, message = "Idempotency key must not exceed 64 characters")
    private String idempotencyKey;

    @Size(max = 255, message = "Failure reason must not exceed 255 characters")
    private String failureReason;
}
