package com.pragati.canteen.enums;

import com.pragati.canteen.exception.InvalidOperationException;

/**
 * Grouping intervals supported for Sales and Revenue Analytics reports.
 */
public enum ReportGrouping {
    DAILY,
    WEEKLY,
    MONTHLY;

    public static ReportGrouping fromValue(String value) {
        if (value == null || value.trim().isEmpty()) {
            return DAILY;
        }
        String normalized = value.trim().toUpperCase();
        for (ReportGrouping g : values()) {
            if (g.name().equals(normalized)) {
                return g;
            }
        }
        throw new InvalidOperationException(
                "Invalid groupBy value '" + value + "'. Supported values: DAILY, WEEKLY, MONTHLY."
        );
    }
}
