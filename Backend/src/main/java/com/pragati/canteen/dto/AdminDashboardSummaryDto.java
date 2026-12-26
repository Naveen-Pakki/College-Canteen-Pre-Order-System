package com.pragati.canteen.dto;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Aggregated operational and financial summary for the Admin Dashboard.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminDashboardSummaryDto {

    private LocalDate summaryDate;
    private String timezone;
    private LocalDateTime generatedAt;

    // Order Statistics
    private long totalOrdersToday;
    private long pendingPaymentOrders;
    private long confirmedOrders;
    private long preparingOrders;
    private long readyForPickupOrders;
    private long completedOrders;
    private long cancelledOrders;
    private long paymentFailedOrders;
    private long expiredOrders;

    // Revenue Statistics (Captured payments only, deduplicated per order)
    private BigDecimal todaysSuccessfulRevenue;
    private BigDecimal totalSuccessfulRevenue;

    // User Statistics
    private long totalRegisteredStudents;
    private long totalRegisteredFaculty;
    private long activeStudents;
    private long activeFaculty;

    // Food & Inventory Statistics
    private long totalActiveFoodItems;
    private int lowStockThreshold;
    private long lowStockFoodItemCount;
    private long outOfStockFoodItemCount;
}
