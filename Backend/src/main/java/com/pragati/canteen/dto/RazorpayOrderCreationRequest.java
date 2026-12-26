package com.pragati.canteen.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotNull;
import lombok.*;

/**
 * Request payload for creating a Razorpay checkout order.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RazorpayOrderCreationRequest {

    @NotNull(message = "Order ID is required to initiate Razorpay checkout.")
    @JsonAlias({"internalOrderId", "order_id", "id"})
    private Long orderId;

    private String receipt;
}

