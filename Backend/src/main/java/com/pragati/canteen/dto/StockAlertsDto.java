package com.pragati.canteen.dto;

import lombok.*;

import java.util.List;

/**
 * Inventory health and low-stock alert payload for Canteen Administrators.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StockAlertsDto {

    private int threshold;
    private long totalActiveItems;
    private long inStockCount;
    private long lowStockCount;
    private long outOfStockCount;
    private List<FoodItemDto> lowStockItems;
    private List<FoodItemDto> outOfStockItems;
    private List<FoodItemDto> stockOverview;
    private List<StockAuditLogDto> recentAdjustments;
}
