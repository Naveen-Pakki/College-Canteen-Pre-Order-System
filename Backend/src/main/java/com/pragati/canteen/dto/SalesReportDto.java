package com.pragati.canteen.dto;

import com.pragati.canteen.enums.PaymentStatus;
import com.pragati.canteen.enums.ReportGrouping;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Aggregated Sales & Revenue Analytics Report DTO.
 * Successful revenue strictly includes deduplicated, verified captured payments only.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SalesReportDto {

    private LocalDate startDate;
    private LocalDate endDate;
    private String timezone;
    private ReportGrouping groupBy;
    private PaymentStatus paymentStatusFilter;

    // Core KPIs (Captured SUCCESS payments only, excluding pending/failed/refunded/duplicates)
    private BigDecimal totalSuccessfulRevenue;
    private long totalCapturedPayments;
    private long totalOrders;
    private long paidOrdersCount;
    private BigDecimal averageOrderValue;

    // Optional filtered breakdown if admin specifically filtered by non-SUCCESS payment status
    private long filteredPaymentRecordsCount;
    private BigDecimal filteredPaymentRecordsAmount;

    // Grouped Period Series (Daily / Weekly / Monthly)
    private List<SalesPeriodDto> groupedRevenue;

    // Previous Equivalent Period Comparison
    private PeriodComparisonDto previousPeriodComparison;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class SalesPeriodDto {
        private String periodLabel;
        private LocalDate periodStart;
        private LocalDate periodEnd;
        private BigDecimal revenue;
        private long capturedPaymentCount;
        private long orderCount;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PeriodComparisonDto {
        private LocalDate previousStartDate;
        private LocalDate previousEndDate;
        private BigDecimal previousSuccessfulRevenue;
        private long previousTotalOrders;
        private BigDecimal revenueChangeAmount;
        private BigDecimal revenueChangePercentage;
        private boolean percentageComparable;
    }
}
