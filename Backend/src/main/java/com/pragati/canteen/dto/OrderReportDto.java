package com.pragati.canteen.dto;

import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import lombok.*;
import org.springframework.data.domain.Page;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Aggregated Order Lifecycle & Payment Status Report DTO.
 * Keeps OrderStatus and PaymentStatus strictly independent.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderReportDto {

    private LocalDate startDate;
    private LocalDate endDate;
    private String timezone;

    private long totalOrders;
    private long completedOrders;
    private long cancelledOrders;
    private long paymentFailedCount;
    private BigDecimal averageOrderValue;

    private Map<OrderStatus, Long> ordersByOrderStatus;
    private Map<PaymentStatus, Long> ordersByPaymentStatus;
    private List<DailyOrderCountDto> dailyOrderCounts;

    private Page<OrderDto> orders;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DailyOrderCountDto {
        private LocalDate date;
        private long orderCount;
        private long completedCount;
        private long cancelledCount;
    }
}
