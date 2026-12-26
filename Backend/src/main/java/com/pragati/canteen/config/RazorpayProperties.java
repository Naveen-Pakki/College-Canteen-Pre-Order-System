package com.pragati.canteen.config;

import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Type-safe configuration properties for Razorpay Cashless Gateway Integration.
 * Pulls credentials securely from environment variables with safe development defaults.
 */
@Slf4j
@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "razorpay")
public class RazorpayProperties {

    /**
     * Public Key ID (safe to share with authorized frontend checkout client).
     */
    private String keyId;

    /**
     * Private API Key Secret (strictly server-side, never exposed to clients).
     */
    private String keySecret;

    /**
     * Secret used to verify authenticity of asynchronous webhook deliveries from Razorpay.
     */
    private String webhookSecret;

    /**
     * Standard currency code for university canteen orders (INR).
     */
    private String currency = "INR";

    /**
     * Merchant display name shown on Razorpay checkout modal.
     */
    private String companyName = "Pragati University Canteen";

    /**
     * Enables or disables live/test Razorpay gateway calls.
     * Defaults to true in POJO for unit tests; configured to false via properties during Demo Mode.
     */
    private boolean enabled = true;

    /**
     * Enables or disables temporary backend-verified Demo Payment checkout.
     */
    private boolean demoEnabled = true;

    /**
     * Whether payment capture is automatically performed on authorization.
     */
    private boolean autoCapture = true;

    @PostConstruct
    public void validate() {
        if (keyId == null || keyId.trim().isEmpty()) {
            log.warn("Razorpay key-id is not configured! Defaulting to test placeholder.");
            this.keyId = "rzp_test_PragatiCanteenTestKey123";
        }
        if (keySecret == null || keySecret.trim().isEmpty()) {
            log.warn("Razorpay key-secret is not configured! Defaulting to test placeholder.");
            this.keySecret = "PragatiTestSecretKey9876543210";
        }
        if (webhookSecret == null || webhookSecret.trim().isEmpty()) {
            log.warn("Razorpay webhook-secret is not configured! Defaulting to test placeholder.");
            this.webhookSecret = "PragatiWebhookSecretKey1234567890";
        }

        log.info("Razorpay Payment Gateway configured successfully. Mode: {}, KeyId prefix: {}",
                keyId.startsWith("rzp_test_") ? "TEST MODE" : "PRODUCTION",
                keyId.length() > 8 ? keyId.substring(0, 8) + "..." : keyId);
    }
}

