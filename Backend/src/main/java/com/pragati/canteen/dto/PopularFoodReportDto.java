package com.pragati.canteen.dto;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Popular Food Items Ranking Report based on immutable order-time snapshots
 * across paid, non-cancelled orders.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PopularFoodReportDto {

    private LocalDate startDate;
    private LocalDate endDate;
    private String timezone;
    private String sortedBy;
    private int limit;
    private long totalUnitsSold;
    private BigDecimal totalSalesRevenue;
    private List<PopularFoodItemStat> items;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PopularFoodItemStat {
        private int rank;
        private String foodName;
        private String categoryName;
        private long totalQuantitySold;
        private BigDecimal totalSalesAmount;
        private long orderCount;
        private BigDecimal averageUnitPrice;
    }
}
