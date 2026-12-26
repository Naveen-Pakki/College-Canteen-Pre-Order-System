package com.pragati.canteen.dto;

import com.pragati.canteen.entity.StockAuditLog;
import lombok.*;

import java.time.LocalDateTime;

/**
 * DTO representing an admin inventory adjustment audit entry.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StockAuditLogDto {

    private Long id;
    private Long foodItemId;
    private String foodName;
    private Integer previousStock;
    private Integer newStock;
    private Integer delta;
    private String adjustedBy;
    private String reason;
    private LocalDateTime adjustedAt;

    public static StockAuditLogDto fromEntity(StockAuditLog log) {
        if (log == null) {
            return null;
        }
        return StockAuditLogDto.builder()
                .id(log.getId())
                .foodItemId(log.getFoodItem() != null ? log.getFoodItem().getId() : null)
                .foodName(log.getFoodNameSnapshot())
                .previousStock(log.getPreviousStock())
                .newStock(log.getNewStock())
                .delta(log.getDelta())
                .adjustedBy(log.getAdjustedBy())
                .reason(log.getReason())
                .adjustedAt(log.getAdjustedAt())
                .build();
    }
}
