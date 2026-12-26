package com.pragati.canteen.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Supported notification categories for order lifecycle and payment events.
 */
public enum NotificationType {
    ORDER_CONFIRMED("Order Confirmed"),
    ORDER_PREPARING("Order Preparing"),
    ORDER_READY("Order Ready for Pickup"),
    ORDER_COMPLETED("Order Completed"),
    PAYMENT_SUCCESS("Payment Successful"),
    PAYMENT_FAILED("Payment Failed"),
    ORDER_CANCELLED("Order Cancelled");

    private final String displayName;

    NotificationType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @JsonValue
    public String toValue() {
        return this.name();
    }

    @JsonCreator
    public static NotificationType fromValue(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String normalized = value.trim().replace(" ", "_").toUpperCase();
        for (NotificationType type : values()) {
            if (type.name().equalsIgnoreCase(normalized) ||
                type.displayName.equalsIgnoreCase(value.trim())) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown notification type: " + value);
    }
}
