package com.pragati.canteen.dto;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Category Sales Performance & Contribution Report DTO.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CategoryPerformanceReportDto {

    private LocalDate startDate;
    private LocalDate endDate;
    private String timezone;
    private long totalQuantitySold;
    private BigDecimal totalSalesAmount;
    private List<CategoryStat> categories;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CategoryStat {
        private String categoryName;
        private long quantitySold;
        private BigDecimal successfulSalesAmount;
        private long orderCount;
        private BigDecimal percentageContribution;
    }
}
