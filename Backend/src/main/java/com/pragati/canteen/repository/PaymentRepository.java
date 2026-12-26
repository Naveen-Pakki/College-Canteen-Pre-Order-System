package com.pragati.canteen.repository;

import com.pragati.canteen.entity.Payment;
import com.pragati.canteen.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Data repository for order payment attempts and transactions.
 */
@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByRazorpayPaymentId(String razorpayPaymentId);

    Optional<Payment> findByRazorpayOrderId(String razorpayOrderId);

    List<Payment> findByOrderIdOrderByCreatedAtDesc(Long orderId);

    Optional<Payment> findByOrderIdAndPaymentStatus(Long orderId, PaymentStatus paymentStatus);

    boolean existsByOrderIdAndPaymentStatus(Long orderId, PaymentStatus paymentStatus);

    Optional<Payment> findByOrderIdAndRazorpayPaymentId(Long orderId, String razorpayPaymentId);

    Optional<Payment> findByOrderIdAndRazorpayOrderId(Long orderId, String razorpayOrderId);

    /**
     * Aggregates revenue for today using only successfully captured payments,
     * deduplicated by order_id so duplicate payment rows/webhook retries never inflate totals.
     */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p " +
           "WHERE p.id IN (" +
           "  SELECT MIN(p2.id) FROM Payment p2 " +
           "  WHERE p2.paymentStatus = com.pragati.canteen.enums.PaymentStatus.SUCCESS " +
           "    AND p2.capturedAt IS NOT NULL " +
           "    AND p2.capturedAt >= :start " +
           "    AND p2.capturedAt < :end " +
           "    AND p2.order.paymentStatus = com.pragati.canteen.enums.PaymentStatus.SUCCESS " +
           "    AND p2.order.orderStatus NOT IN (com.pragati.canteen.enums.OrderStatus.CANCELLED, com.pragati.canteen.enums.OrderStatus.PAYMENT_FAILED, com.pragati.canteen.enums.OrderStatus.EXPIRED) " +
           "  GROUP BY p2.order.id" +
           ")")
    BigDecimal calculateSuccessfulRevenueBetween(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p " +
           "WHERE p.id IN (" +
           "  SELECT MIN(p2.id) FROM Payment p2 " +
           "  WHERE p2.paymentStatus = com.pragati.canteen.enums.PaymentStatus.SUCCESS " +
           "    AND p2.capturedAt IS NOT NULL " +
           "    AND p2.order.paymentStatus = com.pragati.canteen.enums.PaymentStatus.SUCCESS " +
           "    AND p2.order.orderStatus NOT IN (com.pragati.canteen.enums.OrderStatus.CANCELLED, com.pragati.canteen.enums.OrderStatus.PAYMENT_FAILED, com.pragati.canteen.enums.OrderStatus.EXPIRED) " +
           "  GROUP BY p2.order.id" +
           ")")
    BigDecimal calculateTotalSuccessfulRevenue();

    @Query("SELECT COUNT(DISTINCT p.order.id) FROM Payment p " +
           "WHERE p.paymentStatus = com.pragati.canteen.enums.PaymentStatus.SUCCESS " +
           "  AND p.capturedAt IS NOT NULL " +
           "  AND p.capturedAt >= :start " +
           "  AND p.capturedAt < :end " +
           "  AND p.order.paymentStatus = com.pragati.canteen.enums.PaymentStatus.SUCCESS " +
           "  AND p.order.orderStatus NOT IN (com.pragati.canteen.enums.OrderStatus.CANCELLED, com.pragati.canteen.enums.OrderStatus.PAYMENT_FAILED, com.pragati.canteen.enums.OrderStatus.EXPIRED)")
    long countDistinctCapturedOrdersBetween(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

    @Query("SELECT FUNCTION('DATE', p.capturedAt), COALESCE(SUM(p.amount), 0), COUNT(p.id) FROM Payment p " +
           "WHERE p.id IN (" +
           "  SELECT MIN(p2.id) FROM Payment p2 " +
           "  WHERE p2.paymentStatus = com.pragati.canteen.enums.PaymentStatus.SUCCESS " +
           "    AND p2.capturedAt IS NOT NULL " +
           "    AND p2.capturedAt >= :start " +
           "    AND p2.capturedAt < :end " +
           "    AND p2.order.paymentStatus = com.pragati.canteen.enums.PaymentStatus.SUCCESS " +
           "    AND p2.order.orderStatus NOT IN (com.pragati.canteen.enums.OrderStatus.CANCELLED, com.pragati.canteen.enums.OrderStatus.PAYMENT_FAILED, com.pragati.canteen.enums.OrderStatus.EXPIRED) " +
           "  GROUP BY p2.order.id" +
           ") " +
           "GROUP BY FUNCTION('DATE', p.capturedAt) " +
           "ORDER BY FUNCTION('DATE', p.capturedAt) ASC")
    List<Object[]> aggregateDailyCapturedRevenueBetween(
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );

    @Query("SELECT COUNT(p.id), COALESCE(SUM(p.amount), 0) FROM Payment p " +
           "WHERE p.paymentStatus = :paymentStatus " +
           "  AND p.createdAt >= :start " +
           "  AND p.createdAt < :end")
    List<Object[]> aggregatePaymentAttemptsByStatusBetween(
            @Param("paymentStatus") PaymentStatus paymentStatus,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end
    );
}

