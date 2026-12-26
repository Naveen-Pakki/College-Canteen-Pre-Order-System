package com.pragati.canteen.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Tracks received Razorpay webhook notifications to enforce idempotency,
 * audit trail, and replay protection.
 */
@Entity
@Table(
    name = "payment_webhook_events",
    indexes = {
        @Index(name = "idx_webhook_event_id", columnList = "event_id", unique = true),
        @Index(name = "idx_webhook_event_type", columnList = "event_type"),
        @Index(name = "idx_webhook_rzp_order_id", columnList = "razorpay_order_id")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentWebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false, unique = true, length = 100)
    private String eventId;

    @Column(name = "event_type", nullable = false, length = 64)
    private String eventType;

    @Column(name = "razorpay_order_id", length = 64)
    private String razorpayOrderId;

    @Column(name = "razorpay_payment_id", length = 64)
    private String razorpayPaymentId;

    @Column(name = "processed", nullable = false)
    private boolean processed;

    @Column(name = "status", length = 32)
    private String status;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Lob
    @Column(name = "payload", columnDefinition = "LONGTEXT")
    private String payload;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;
}

