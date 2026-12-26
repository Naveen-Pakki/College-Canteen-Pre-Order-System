package com.pragati.canteen.dto;

import lombok.*;

/**
 * Public non-sensitive payment mode flags exposed to authenticated checkout clients.
 * Contains no secrets or credentials.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentConfigResponse {
    private boolean demoPaymentEnabled;
    private boolean razorpayEnabled;
    private String demoNotice;
}
