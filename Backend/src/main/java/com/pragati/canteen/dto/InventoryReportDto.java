package com.pragati.canteen.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Comprehensive Inventory & Stock Adjustment Activity Report DTO.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventoryReportDto {

    private int lowStockThreshold;
    private String timezone;
    private LocalDateTime generatedAt;
    private long totalActiveItems;
    private long inStockCount;
    private long lowStockCount;
    private long outOfStockCount;
    private long totalStockUnitsAvailable;
    private long totalStockAdjustmentsCount;

    private List<FoodItemDto> activeFoodItems;
    private List<FoodItemDto> lowStockItems;
    private List<FoodItemDto> outOfStockItems;
    private List<StockAuditLogDto> recentStockAdjustments;
}
