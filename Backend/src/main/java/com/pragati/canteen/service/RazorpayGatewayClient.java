package com.pragati.canteen.service;

import com.razorpay.RazorpayException;
import org.json.JSONObject;

/**
 * Abstraction over the Razorpay Java SDK client.
 * Decouples domain logic from external gateway SDK calls, enabling
 * deterministic unit testing, mocking, and error simulation.
 */
public interface RazorpayGatewayClient {

    /**
     * Creates an order with Razorpay server.
     */
    com.razorpay.Order createOrder(JSONObject options) throws RazorpayException;

    /**
     * Fetches real-time payment details from Razorpay server.
     */
    com.razorpay.Payment fetchPayment(String paymentId) throws RazorpayException;

    /**
     * Verifies payment signature using HMAC-SHA256 and constant-time comparison.
     */
    boolean verifyPaymentSignature(String razorpayOrderId, String razorpayPaymentId, String signature, String secret);

    /**
     * Verifies webhook payload signature using HMAC-SHA256 and constant-time comparison.
     */
    boolean verifyWebhookSignature(String payload, String signature, String webhookSecret);
}

