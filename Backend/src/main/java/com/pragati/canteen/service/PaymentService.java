package com.pragati.canteen.service;

import com.pragati.canteen.config.RazorpayProperties;
import com.pragati.canteen.dto.*;
import com.pragati.canteen.entity.Order;
import com.pragati.canteen.entity.Payment;
import com.pragati.canteen.entity.PaymentWebhookEvent;
import com.pragati.canteen.entity.User;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import com.pragati.canteen.enums.Role;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.exception.ResourceNotFoundException;
import com.pragati.canteen.repository.OrderRepository;
import com.pragati.canteen.repository.PaymentRepository;
import com.pragati.canteen.repository.PaymentWebhookEventRepository;
import com.razorpay.RazorpayException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Core business service for Razorpay Cashless Gateway Integration.
 * Implements server-side order generation, cryptographic signature validation,
 * real-time capture verification, webhook idempotency, and exact-once inventory safety.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentWebhookEventRepository webhookEventRepository;
    private final OrderService orderService;
    private final RazorpayGatewayClient razorpayGatewayClient;
    private final RazorpayProperties razorpayProperties;
    private final OrderStatusHistoryService orderStatusHistoryService;
    private final NotificationService notificationService;

    /**
     * Exposes public non-sensitive payment mode flags (Demo vs Razorpay) for frontend checkout.
     */
    @Transactional(readOnly = true)
    public PaymentConfigResponse getPaymentConfig() {
        return PaymentConfigResponse.builder()
                .demoPaymentEnabled(razorpayProperties.isDemoEnabled())
                .razorpayEnabled(razorpayProperties.isEnabled())
                .demoNotice("Demo Mode – No real money will be charged.")
                .build();
    }

    /**
     * Temporary Demo Checkout handler: confirms or fails an order strictly through the backend
     * without calling Razorpay APIs or exposing payment secrets.
     * Supports idempotency, ownership validation, single stock restoration on failure, and pickup ticket readiness.
     */
    @Transactional
    public PaymentVerificationResponse processDemoPayment(DemoPaymentRequest request) {
        if (!razorpayProperties.isDemoEnabled()) {
            throw new InvalidOperationException("Demo payment mode is currently disabled.");
        }
        if (request == null || request.getOrderId() == null) {
            throw new InvalidOperationException("Order ID is required to process demo payment.");
        }

        User currentUser = orderService.getCurrentAuthenticatedUser();
        Order order = orderRepository.findById(request.getOrderId())
                .orElseThrow(() -> new ResourceNotFoundException("Order with ID " + request.getOrderId() + " not found."));

        verifyOrderAccess(order, currentUser);

        String requestedOutcome = request.getOutcome() != null
                ? request.getOutcome().trim().toUpperCase()
                : "SUCCESS";
        if (!"SUCCESS".equals(requestedOutcome) && !"FAILED".equals(requestedOutcome)) {
            throw new InvalidOperationException("Invalid demo payment outcome '" + request.getOutcome() + "'. Must be SUCCESS or FAILED.");
        }

        // 1. Idempotency: Already paid & confirmed order returns safe idempotent response
        if (order.getPaymentStatus() == PaymentStatus.SUCCESS &&
                (order.getOrderStatus() == OrderStatus.CONFIRMED ||
                 order.getOrderStatus() == OrderStatus.PREPARING ||
                 order.getOrderStatus() == OrderStatus.READY_FOR_PICKUP ||
                 order.getOrderStatus() == OrderStatus.COMPLETED)) {
            log.info("Demo payment idempotency hit for already confirmed order id={} ({})",
                    order.getId(), order.getOrderNumber());
            return PaymentVerificationResponse.builder()
                    .success(true)
                    .message("Demo payment already verified and order confirmed (idempotent).")
                    .orderId(order.getId())
                    .orderNumber(order.getOrderNumber())
                    .tokenNumber(order.getTokenNumber())
                    .razorpayOrderId(order.getRazorpayOrderId())
                    .razorpayPaymentId(order.getRazorpayPaymentId())
                    .amount(order.getTotalAmount())
                    .orderStatus(order.getOrderStatus())
                    .paymentStatus(order.getPaymentStatus())
                    .build();
        }

        // 2. Idempotency: Already marked PAYMENT_FAILED and caller repeats FAILED
        if ("FAILED".equals(requestedOutcome) &&
                order.getOrderStatus() == OrderStatus.PAYMENT_FAILED &&
                order.getPaymentStatus() == PaymentStatus.FAILED) {
            return PaymentVerificationResponse.builder()
                    .success(false)
                    .message("Demo payment failure already recorded (idempotent).")
                    .orderId(order.getId())
                    .orderNumber(order.getOrderNumber())
                    .tokenNumber(order.getTokenNumber())
                    .amount(order.getTotalAmount())
                    .orderStatus(order.getOrderStatus())
                    .paymentStatus(order.getPaymentStatus())
                    .build();
        }

        // 3. Reject terminal or non-payable states
        if (order.getOrderStatus() == OrderStatus.CANCELLED ||
                order.getOrderStatus() == OrderStatus.EXPIRED ||
                order.getOrderStatus() == OrderStatus.PAYMENT_FAILED ||
                order.getOrderStatus() == OrderStatus.COMPLETED) {
            throw new InvalidOperationException(
                    "Cannot process demo payment: Order " + order.getOrderNumber() +
                    " is already in status '" + order.getOrderStatus() + "'."
            );
        }

        // 4. Enforce 15-minute reservation expiry window
        if (order.getPaymentExpiresAt() != null && LocalDateTime.now().isAfter(order.getPaymentExpiresAt())) {
            OrderStatus prevStatus = order.getOrderStatus();
            orderService.restoreStockIfReserved(order);
            order.setOrderStatus(OrderStatus.EXPIRED);
            order.setAdminNote("Order expired before demo payment completion.");
            Order savedExpired = orderRepository.save(order);
            if (orderStatusHistoryService != null && prevStatus != OrderStatus.EXPIRED) {
                orderStatusHistoryService.recordStatusChange(
                        savedExpired,
                        prevStatus,
                        OrderStatus.EXPIRED,
                        currentUser.getRegistrationId(),
                        currentUser.getRole() != null ? currentUser.getRole().name() : "USER",
                        "Order expired before demo payment completion."
                );
            }
            throw new InvalidOperationException("Payment window for this order has expired. Please place a new order.");
        }

        BigDecimal totalAmount = order.getTotalAmount();
        if (totalAmount == null || totalAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidOperationException("Order amount must be greater than zero.");
        }

        String demoOrderRef = "DEMO-ORD-" + order.getOrderNumber();

        // 5. Handle Simulated Failure safely (restore stock once, keep order unconfirmed)
        if ("FAILED".equals(requestedOutcome)) {
            String reason = (request.getFailureReason() != null && !request.getFailureReason().trim().isEmpty())
                    ? request.getFailureReason().trim()
                    : "Simulated demo payment failure.";
            String demoFailRef = "DEMO-FAIL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

            OrderStatus prevStatus = order.getOrderStatus();
            orderService.restoreStockIfReserved(order);
            order.setOrderStatus(OrderStatus.PAYMENT_FAILED);
            order.setPaymentStatus(PaymentStatus.FAILED);
            order.setPaymentMethod("DEMO_PAYMENT");
            order.setCancellationReason(reason);
            Order savedFailed = orderRepository.save(order);

            Payment failedPayment = Payment.builder()
                    .order(savedFailed)
                    .razorpayOrderId(demoOrderRef)
                    .razorpayPaymentId(demoFailRef)
                    .amount(totalAmount)
                    .currency(razorpayProperties.getCurrency())
                    .paymentStatus(PaymentStatus.FAILED)
                    .paymentMethod("DEMO_PAYMENT")
                    .signatureVerified(false)
                    .failureReason(reason)
                    .build();
            paymentRepository.save(failedPayment);

            if (orderStatusHistoryService != null && prevStatus != OrderStatus.PAYMENT_FAILED) {
                orderStatusHistoryService.recordStatusChange(
                        savedFailed,
                        prevStatus,
                        OrderStatus.PAYMENT_FAILED,
                        currentUser.getRegistrationId(),
                        currentUser.getRole() != null ? currentUser.getRole().name() : "USER",
                        reason
                );
            }
            if (notificationService != null) {
                notificationService.notifyPaymentFailed(savedFailed, reason);
            }

            log.info("Demo payment failed for order id={} ({}). Reserved stock restored.", savedFailed.getId(), savedFailed.getOrderNumber());
            return PaymentVerificationResponse.builder()
                    .success(false)
                    .message(reason)
                    .orderId(savedFailed.getId())
                    .orderNumber(savedFailed.getOrderNumber())
                    .tokenNumber(savedFailed.getTokenNumber())
                    .razorpayOrderId(demoOrderRef)
                    .razorpayPaymentId(demoFailRef)
                    .amount(totalAmount)
                    .orderStatus(savedFailed.getOrderStatus())
                    .paymentStatus(savedFailed.getPaymentStatus())
                    .build();
        }

        // 6. Handle Simulated Success atomically via OrderService.confirmPayment
        String demoPayRef = "DEMO-PAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Payment demoSuccessPayment = Payment.builder()
                .order(order)
                .razorpayOrderId(demoOrderRef)
                .razorpayPaymentId(demoPayRef)
                .amount(totalAmount)
                .currency(razorpayProperties.getCurrency())
                .paymentStatus(PaymentStatus.SUCCESS)
                .paymentMethod("DEMO_PAYMENT")
                .signatureVerified(false)
                .capturedAt(LocalDateTime.now())
                .build();
        paymentRepository.save(demoSuccessPayment);

        order.setPaymentMethod("DEMO_PAYMENT");
        OrderDto confirmed = orderService.confirmPayment(order.getId(), demoPayRef, demoOrderRef);

        String resolvedOrderNumber = (confirmed != null && confirmed.getOrderNumber() != null)
                ? confirmed.getOrderNumber() : order.getOrderNumber();
        String resolvedToken = (confirmed != null && confirmed.getTokenNumber() != null)
                ? confirmed.getTokenNumber() : order.getTokenNumber();
        OrderStatus resolvedOrderStatus = (confirmed != null && confirmed.getOrderStatus() != null)
                ? confirmed.getOrderStatus() : order.getOrderStatus();
        PaymentStatus resolvedPaymentStatus = (confirmed != null && confirmed.getPaymentStatus() != null)
                ? confirmed.getPaymentStatus() : order.getPaymentStatus();
        BigDecimal resolvedAmount = (confirmed != null && confirmed.getTotalAmount() != null)
                ? confirmed.getTotalAmount() : order.getTotalAmount();

        log.info("Demo payment succeeded and confirmed order id={} (orderNumber={}, token={}, ref={})",
                order.getId(), resolvedOrderNumber, resolvedToken, demoPayRef);

        return PaymentVerificationResponse.builder()
                .success(true)
                .message("Demo payment processed and order confirmed successfully.")
                .orderId(order.getId())
                .orderNumber(resolvedOrderNumber)
                .tokenNumber(resolvedToken)
                .razorpayOrderId(demoOrderRef)
                .razorpayPaymentId(demoPayRef)
                .amount(resolvedAmount)
                .orderStatus(resolvedOrderStatus)
                .paymentStatus(resolvedPaymentStatus)
                .build();
    }

    /**
     * Step 1: Creates a server-side Razorpay order for an existing pending internal order.
     * Enforces user ownership, prevents duplicate payment of completed orders,
     * and accurately converts INR to paise using BigDecimal.
     */
    @Transactional
    public RazorpayOrderResponse createRazorpayOrder(RazorpayOrderCreationRequest request) {
        if (!razorpayProperties.isEnabled()) {
            throw new InvalidOperationException("Razorpay payment gateway is temporarily disabled. Please use Demo Payment.");
        }
        if (request == null || request.getOrderId() == null) {
            throw new InvalidOperationException("Order ID is required to initiate Razorpay checkout.");
        }

        User currentUser = orderService.getCurrentAuthenticatedUser();
        Order order = orderRepository.findById(request.getOrderId())
                .orElseThrow(() -> new ResourceNotFoundException("Order with ID " + request.getOrderId() + " not found."));

        verifyOrderAccess(order, currentUser);

        // 1. Check if order is already paid
        if (order.getPaymentStatus() == PaymentStatus.SUCCESS) {
            throw new InvalidOperationException(
                    "Order " + order.getOrderNumber() + " is already paid and confirmed."
            );
        }

        // 2. Check if order is in a terminal or invalid state
        if (order.getOrderStatus() == OrderStatus.CANCELLED ||
            order.getOrderStatus() == OrderStatus.EXPIRED ||
            order.getOrderStatus() == OrderStatus.PAYMENT_FAILED ||
            order.getOrderStatus() == OrderStatus.COMPLETED) {
            throw new InvalidOperationException(
                    "Cannot initiate payment: Order is in status '" + order.getOrderStatus() + "'."
            );
        }

        // 3. Check checkout window expiry (15 minutes)
        if (order.getPaymentExpiresAt() != null && LocalDateTime.now().isAfter(order.getPaymentExpiresAt())) {
            OrderStatus prevStatus = order.getOrderStatus();
            orderService.restoreStockIfReserved(order);
            order.setOrderStatus(OrderStatus.EXPIRED);
            order.setAdminNote("Order expired during checkout attempt.");
            Order savedExpired = orderRepository.save(order);
            if (orderStatusHistoryService != null && prevStatus != OrderStatus.EXPIRED) {
                orderStatusHistoryService.recordStatusChange(
                        savedExpired,
                        prevStatus,
                        OrderStatus.EXPIRED,
                        currentUser.getRegistrationId(),
                        currentUser.getRole() != null ? currentUser.getRole().name() : "USER",
                        "Order expired during checkout attempt."
                );
            }
            throw new InvalidOperationException("Payment window for this order has expired. Please place a new order.");
        }

        // 4. Accurately calculate amount in paise (1 INR = 100 paise) using BigDecimal
        BigDecimal totalAmount = order.getTotalAmount();
        if (totalAmount == null || totalAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidOperationException("Order amount must be greater than zero.");
        }

        long amountInPaise = totalAmount.multiply(new BigDecimal("100"))
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();

        // 5. Build options and call Razorpay SDK
        String razorpayOrderId;
        try {
            JSONObject options = new JSONObject();
            options.put("amount", amountInPaise);
            options.put("currency", razorpayProperties.getCurrency());
            options.put("receipt", order.getOrderNumber());
            options.put("payment_capture", razorpayProperties.isAutoCapture() ? 1 : 0);

            JSONObject notes = new JSONObject();
            notes.put("internalOrderId", order.getId().toString());
            notes.put("orderNumber", order.getOrderNumber());
            notes.put("customerRegistrationId", order.getUser().getRegistrationId());
            notes.put("customerEmail", order.getUser().getEmail());
            options.put("notes", notes);

            com.razorpay.Order rzpOrder = razorpayGatewayClient.createOrder(options);
            razorpayOrderId = rzpOrder.get("id");
            log.info("Created Razorpay Order id='{}' for internal order='{}' (amount={} paise)",
                    razorpayOrderId, order.getOrderNumber(), amountInPaise);

        } catch (RazorpayException e) {
            log.error("Failed to create Razorpay Order for internal order id={}: {}", order.getId(), e.getMessage());
            throw new InvalidOperationException("Payment gateway communication failed: " + e.getMessage());
        }

        // 6. Associate Razorpay Order ID with the internal order and record pending payment
        order.setRazorpayOrderId(razorpayOrderId);
        orderRepository.save(order);

        // Record payment attempt
        Payment payment = Payment.builder()
                .order(order)
                .razorpayOrderId(razorpayOrderId)
                .amount(totalAmount)
                .currency(razorpayProperties.getCurrency())
                .paymentStatus(PaymentStatus.PENDING)
                .paymentMethod("RAZORPAY")
                .signatureVerified(false)
                .build();
        paymentRepository.save(payment);

        return RazorpayOrderResponse.builder()
                .keyId(razorpayProperties.getKeyId())
                .orderId(order.getId())
                .orderNumber(order.getOrderNumber())
                .razorpayOrderId(razorpayOrderId)
                .amountInPaise(amountInPaise)
                .amount(totalAmount)
                .currency(razorpayProperties.getCurrency())
                .userEmail(order.getUser().getEmail())
                .userName(order.getUser().getFullName())
                .userPhone(order.getUser().getPhone())
                .build();
    }

    /**
     * Step 2: Verifies cryptographic payment signature and real-time capture status.
     * Enforces server-side order ID matching, constant-time HMAC-SHA256 signature verification,
     * server-side payment capture verification, idempotency, and exact-once confirmation.
     */
    @Transactional
    public PaymentVerificationResponse verifyPayment(PaymentVerificationRequest request) {
        if (!razorpayProperties.isEnabled()) {
            throw new InvalidOperationException("Razorpay payment gateway is temporarily disabled. Please use Demo Payment.");
        }
        if (request == null || request.getInternalOrderId() == null) {
            throw new InvalidOperationException("Internal order ID is required for verification.");
        }

        User currentUser = orderService.getCurrentAuthenticatedUser();
        Order order = orderRepository.findById(request.getInternalOrderId())
                .orElseThrow(() -> new ResourceNotFoundException("Order with ID " + request.getInternalOrderId() + " not found."));

        verifyOrderAccess(order, currentUser);

        String paymentId = request.getRazorpayPaymentId();
        String submittedOrderId = request.getRazorpayOrderId();
        String signature = request.getRazorpaySignature();

        // 1. Idempotency Check: Already verified & confirmed with this payment ID
        if (order.getPaymentStatus() == PaymentStatus.SUCCESS &&
            Objects.equals(order.getRazorpayPaymentId(), paymentId)) {
            log.info("Payment id={} already verified and confirmed for order {}. Returning idempotent success.",
                    paymentId, order.getOrderNumber());
            return PaymentVerificationResponse.builder()
                    .success(true)
                    .message("Payment already verified and confirmed (idempotent).")
                    .orderId(order.getId())
                    .orderNumber(order.getOrderNumber())
                    .tokenNumber(order.getTokenNumber())
                    .razorpayOrderId(order.getRazorpayOrderId())
                    .razorpayPaymentId(order.getRazorpayPaymentId())
                    .amount(order.getTotalAmount())
                    .orderStatus(order.getOrderStatus())
                    .paymentStatus(order.getPaymentStatus())
                    .build();
        }

        // 2. Validate Razorpay Order ID against server-stored order ID
        String storedOrderId = order.getRazorpayOrderId();
        if (storedOrderId == null || storedOrderId.trim().isEmpty()) {
            throw new InvalidOperationException("No Razorpay order was initiated for order " + order.getOrderNumber());
        }

        if (!storedOrderId.equals(submittedOrderId)) {
            log.warn("Razorpay Order ID mismatch for order {}. Server stored='{}', Submitted='{}'",
                    order.getOrderNumber(), storedOrderId, submittedOrderId);
            throw new InvalidOperationException("Submitted Razorpay Order ID does not match server record.");
        }

        // 3. Cryptographic Signature Verification using server-stored Order ID and Secret Key
        boolean signatureValid = razorpayGatewayClient.verifyPaymentSignature(
                storedOrderId,
                paymentId,
                signature,
                razorpayProperties.getKeySecret()
        );

        if (!signatureValid) {
            log.error("Invalid payment signature received for order {} (paymentId={})", order.getOrderNumber(), paymentId);
            recordFailedPayment(order, storedOrderId, paymentId, "Invalid HMAC-SHA256 signature");
            throw new InvalidOperationException("Invalid Razorpay payment signature.");
        }

        // 4. Server-Side Payment Status & Capture Verification via Razorpay API
        com.razorpay.Payment rzpPayment;
        try {
            rzpPayment = razorpayGatewayClient.fetchPayment(paymentId);
        } catch (RazorpayException e) {
            log.error("Failed to fetch payment details from Razorpay for id={}: {}", paymentId, e.getMessage());
            throw new InvalidOperationException("Failed to verify payment status with gateway: " + e.getMessage());
        }

        // 4a. Verify Payment ID matches
        String fetchedPaymentId = rzpPayment.get("id");
        if (!Objects.equals(fetchedPaymentId, paymentId)) {
            throw new InvalidOperationException("Payment ID mismatch from gateway response.");
        }

        // 4b. Verify Order ID matches
        String fetchedOrderId = rzpPayment.has("order_id") ? rzpPayment.get("order_id") : null;
        if (!Objects.equals(fetchedOrderId, storedOrderId)) {
            throw new InvalidOperationException("Payment belongs to a different Razorpay order: " + fetchedOrderId);
        }

        // 4c. Verify Currency matches
        String fetchedCurrency = rzpPayment.has("currency") ? rzpPayment.get("currency") : null;
        if (!razorpayProperties.getCurrency().equalsIgnoreCase(fetchedCurrency)) {
            throw new InvalidOperationException("Payment currency mismatch. Expected: " + razorpayProperties.getCurrency() + ", Received: " + fetchedCurrency);
        }

        // 4d. Verify Amount matches database order amount
        long expectedPaise = order.getTotalAmount().multiply(new BigDecimal("100"))
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();
        Number fetchedAmountNum = rzpPayment.get("amount");
        long fetchedPaise = fetchedAmountNum != null ? fetchedAmountNum.longValue() : 0L;

        if (expectedPaise != fetchedPaise) {
            throw new InvalidOperationException("Payment amount mismatch. Expected: " + expectedPaise + " paise, Received: " + fetchedPaise + " paise.");
        }

        // 4e. Verify Captured Status
        String paymentStatusStr = rzpPayment.get("status");
        boolean isCaptured = "captured".equalsIgnoreCase(paymentStatusStr) ||
                (rzpPayment.has("captured") && Boolean.TRUE.equals(rzpPayment.get("captured")));

        if (!isCaptured) {
            log.warn("Payment id={} is not captured (status='{}') for order {}", paymentId, paymentStatusStr, order.getOrderNumber());
            recordFailedPayment(order, storedOrderId, paymentId, "Payment authorized but not captured (status: " + paymentStatusStr + ")");
            throw new InvalidOperationException("Payment is not captured by gateway (current status: " + paymentStatusStr + ").");
        }

        // 5. Guard against confirming already expired orders
        if (order.getOrderStatus() == OrderStatus.EXPIRED || order.getOrderStatus() == OrderStatus.CANCELLED) {
            log.warn("Payment id={} succeeded for expired/cancelled order {}. Recording payment without confirmation.",
                    paymentId, order.getOrderNumber());
            recordSuccessfulPayment(order, storedOrderId, paymentId, rzpPayment);
            throw new InvalidOperationException(
                    "Order " + order.getOrderNumber() + " has expired. Payment was logged. Please contact canteen counter for token issue."
            );
        }

        // 6. Record Successful Payment
        Payment payment = recordSuccessfulPayment(order, storedOrderId, paymentId, rzpPayment);

        // 7. Confirm Order via OrderService
        String method = rzpPayment.has("method") ? rzpPayment.get("method") : "RAZORPAY";
        order.setPaymentMethod(method);
        orderService.confirmPayment(order.getId(), paymentId, storedOrderId);

        log.info("Successfully verified and confirmed order id={} (orderNumber={}, token={}, paymentId={})",
                order.getId(), order.getOrderNumber(), order.getTokenNumber(), paymentId);

        return PaymentVerificationResponse.builder()
                .success(true)
                .message("Payment verified and order confirmed successfully.")
                .orderId(order.getId())
                .orderNumber(order.getOrderNumber())
                .tokenNumber(order.getTokenNumber())
                .razorpayOrderId(storedOrderId)
                .razorpayPaymentId(paymentId)
                .amount(order.getTotalAmount())
                .orderStatus(order.getOrderStatus())
                .paymentStatus(order.getPaymentStatus())
                .build();
    }

    /**
     * Step 3: Processes asynchronous webhook notifications from Razorpay with
     * strict webhook signature validation and idempotency protection.
     */
    @Transactional
    public String processWebhook(String rawPayload, String signature, String headerEventId) {
        if (!razorpayProperties.isEnabled()) {
            throw new InvalidOperationException("Razorpay webhook processing is currently disabled.");
        }
        if (signature == null || signature.trim().isEmpty()) {
            throw new InvalidOperationException("Webhook signature header 'X-Razorpay-Signature' is required.");
        }

        // 1. Verify Webhook Signature using RAZORPAY_WEBHOOK_SECRET
        boolean signatureValid = razorpayGatewayClient.verifyWebhookSignature(
                rawPayload,
                signature.trim(),
                razorpayProperties.getWebhookSecret()
        );

        if (!signatureValid) {
            log.error("Invalid Razorpay webhook signature detected!");
            throw new InvalidOperationException("Invalid Razorpay webhook signature.");
        }

        // 2. Parse Webhook Event JSON
        JSONObject json;
        try {
            json = new JSONObject(rawPayload);
        } catch (Exception e) {
            throw new InvalidOperationException("Failed to parse webhook JSON payload: " + e.getMessage());
        }

        String eventType = json.optString("event", "unknown");
        String eventId = json.has("event_id") ? json.getString("event_id") :
                (headerEventId != null && !headerEventId.trim().isEmpty() ? headerEventId.trim() : UUID.randomUUID().toString());

        // 3. Idempotency Check: Has this event already been processed?
        if (webhookEventRepository.existsByEventId(eventId)) {
            log.info("Webhook event id='{}' type='{}' was already processed. Returning idempotent response.", eventId, eventType);
            return "Webhook event already processed (idempotent).";
        }

        // 4. Record new webhook event
        PaymentWebhookEvent webhookEvent = PaymentWebhookEvent.builder()
                .eventId(eventId)
                .eventType(eventType)
                .processed(false)
                .payload(rawPayload)
                .build();

        // 5. Process supported events
        try {
            if ("payment.captured".equalsIgnoreCase(eventType)) {
                handlePaymentCapturedWebhook(json, webhookEvent);
            } else if ("payment.failed".equalsIgnoreCase(eventType)) {
                handlePaymentFailedWebhook(json, webhookEvent);
            } else if ("order.paid".equalsIgnoreCase(eventType)) {
                handleOrderPaidWebhook(json, webhookEvent);
            } else {
                webhookEvent.setStatus("IGNORED");
                webhookEvent.setProcessed(true);
                webhookEvent.setProcessedAt(LocalDateTime.now());
                log.info("Ignored unhandled webhook event: {}", eventType);
            }
        } catch (Exception e) {
            webhookEvent.setStatus("FAILED");
            webhookEvent.setFailureReason(e.getMessage());
            webhookEvent.setProcessed(false);
            webhookEventRepository.save(webhookEvent);
            log.error("Failed processing webhook event {}: {}", eventId, e.getMessage(), e);
            throw e;
        }

        webhookEventRepository.save(webhookEvent);
        return "Webhook processed successfully: " + eventType;
    }

    /**
     * Retrieves an individual payment record by ID, checking authorization.
     */
    @Transactional(readOnly = true)
    public PaymentDto getPaymentById(Long paymentId) {
        User currentUser = orderService.getCurrentAuthenticatedUser();
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment with ID " + paymentId + " not found."));

        verifyOrderAccess(payment.getOrder(), currentUser);
        return PaymentDto.fromEntity(payment);
    }

    /**
     * Retrieves an individual payment record by Razorpay payment ID, checking authorization.
     */
    @Transactional(readOnly = true)
    public PaymentDto getPaymentByRazorpayPaymentId(String razorpayPaymentId) {
        User currentUser = orderService.getCurrentAuthenticatedUser();
        Payment payment = paymentRepository.findByRazorpayPaymentId(razorpayPaymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment with Razorpay ID " + razorpayPaymentId + " not found."));

        verifyOrderAccess(payment.getOrder(), currentUser);
        return PaymentDto.fromEntity(payment);
    }

    /**
     * Retrieves real-time payment status and expiry state for an order.
     */
    @Transactional(readOnly = true)
    public OrderPaymentStatusDto getOrderPaymentStatus(Long orderId) {
        User currentUser = orderService.getCurrentAuthenticatedUser();
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order with ID " + orderId + " not found."));

        verifyOrderAccess(order, currentUser);
        return OrderPaymentStatusDto.fromEntity(order);
    }

    /**
     * Retrieves all payment attempts for an order.
     */
    @Transactional(readOnly = true)
    public List<PaymentDto> getPaymentsByOrderId(Long orderId) {
        User currentUser = orderService.getCurrentAuthenticatedUser();
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order with ID " + orderId + " not found."));

        verifyOrderAccess(order, currentUser);
        return paymentRepository.findByOrderIdOrderByCreatedAtDesc(orderId).stream()
                .map(PaymentDto::fromEntity)
                .collect(Collectors.toList());
    }

    // -------------------------------------------------------------------
    // Internal Webhook Event Handlers
    // -------------------------------------------------------------------

    private void handlePaymentCapturedWebhook(JSONObject json, PaymentWebhookEvent webhookEvent) {
        JSONObject paymentObj = json.getJSONObject("payload").getJSONObject("payment").getJSONObject("entity");
        String paymentId = paymentObj.getString("id");
        String razorpayOrderId = paymentObj.optString("order_id", null);
        String method = paymentObj.optString("method", "RAZORPAY");

        webhookEvent.setRazorpayPaymentId(paymentId);
        webhookEvent.setRazorpayOrderId(razorpayOrderId);

        if (razorpayOrderId == null) {
            webhookEvent.setStatus("SKIPPED_NO_ORDER_ID");
            webhookEvent.setProcessed(true);
            webhookEvent.setProcessedAt(LocalDateTime.now());
            return;
        }

        Optional<Order> orderOpt = orderRepository.findByRazorpayOrderId(razorpayOrderId);
        if (orderOpt.isEmpty()) {
            log.warn("Webhook received payment.captured for unknown Razorpay order: {}", razorpayOrderId);
            webhookEvent.setStatus("ORDER_NOT_FOUND");
            webhookEvent.setProcessed(true);
            webhookEvent.setProcessedAt(LocalDateTime.now());
            return;
        }

        Order order = orderOpt.get();

        // If order was already confirmed, ensure payment record is up to date
        if (order.getOrderStatus() == OrderStatus.CONFIRMED ||
            order.getOrderStatus() == OrderStatus.PREPARING ||
            order.getOrderStatus() == OrderStatus.READY_FOR_PICKUP ||
            order.getOrderStatus() == OrderStatus.COMPLETED) {
            recordSuccessfulPayment(order, razorpayOrderId, paymentId, method);
            webhookEvent.setStatus("SUCCESS_ALREADY_CONFIRMED");
            webhookEvent.setProcessed(true);
            webhookEvent.setProcessedAt(LocalDateTime.now());
            return;
        }

        // If order was expired, log payment but don't confirm
        if (order.getOrderStatus() == OrderStatus.EXPIRED || order.getOrderStatus() == OrderStatus.CANCELLED) {
            recordSuccessfulPayment(order, razorpayOrderId, paymentId, method);
            webhookEvent.setStatus("CAPTURED_AFTER_EXPIRY");
            webhookEvent.setProcessed(true);
            webhookEvent.setProcessedAt(LocalDateTime.now());
            return;
        }

        // Confirm pending order
        recordSuccessfulPayment(order, razorpayOrderId, paymentId, method);
        order.setPaymentMethod(method);
        orderService.confirmPayment(order.getId(), paymentId, razorpayOrderId);

        webhookEvent.setStatus("SUCCESS");
        webhookEvent.setProcessed(true);
        webhookEvent.setProcessedAt(LocalDateTime.now());
        log.info("Webhook successfully confirmed order id={} (orderNumber={})", order.getId(), order.getOrderNumber());
    }

    private void handlePaymentFailedWebhook(JSONObject json, PaymentWebhookEvent webhookEvent) {
        JSONObject paymentObj = json.getJSONObject("payload").getJSONObject("payment").getJSONObject("entity");
        String paymentId = paymentObj.getString("id");
        String razorpayOrderId = paymentObj.optString("order_id", null);
        String reason = paymentObj.optString("error_description", "Payment failed on gateway");

        webhookEvent.setRazorpayPaymentId(paymentId);
        webhookEvent.setRazorpayOrderId(razorpayOrderId);

        if (razorpayOrderId != null) {
            orderRepository.findByRazorpayOrderId(razorpayOrderId).ifPresent(order -> {
                if (order.getOrderStatus() == OrderStatus.PENDING_PAYMENT) {
                    orderService.restoreStockIfReserved(order); // Exactly once
                    order.setOrderStatus(OrderStatus.PAYMENT_FAILED);
                    order.setPaymentStatus(PaymentStatus.FAILED);
                    order.setCancellationReason(reason);
                    Order savedFailed = orderRepository.save(order);
                    if (orderStatusHistoryService != null) {
                        orderStatusHistoryService.recordStatusChange(
                                savedFailed,
                                OrderStatus.PENDING_PAYMENT,
                                OrderStatus.PAYMENT_FAILED,
                                "RAZORPAY_WEBHOOK",
                                "SYSTEM",
                                reason
                        );
                    }
                    if (notificationService != null) {
                        notificationService.notifyPaymentFailed(savedFailed, reason);
                    }
                }
                recordFailedPayment(order, razorpayOrderId, paymentId, reason);
            });
        }

        webhookEvent.setStatus("SUCCESS_FAILED_RECORDED");
        webhookEvent.setProcessed(true);
        webhookEvent.setProcessedAt(LocalDateTime.now());
    }

    private void handleOrderPaidWebhook(JSONObject json, PaymentWebhookEvent webhookEvent) {
        JSONObject orderObj = json.getJSONObject("payload").getJSONObject("order").getJSONObject("entity");
        String razorpayOrderId = orderObj.getString("id");
        webhookEvent.setRazorpayOrderId(razorpayOrderId);

        orderRepository.findByRazorpayOrderId(razorpayOrderId).ifPresent(order -> {
            if (order.getOrderStatus() == OrderStatus.PENDING_PAYMENT) {
                orderService.confirmPayment(order.getId(), order.getRazorpayPaymentId(), razorpayOrderId);
            }
        });

        webhookEvent.setStatus("SUCCESS");
        webhookEvent.setProcessed(true);
        webhookEvent.setProcessedAt(LocalDateTime.now());
    }

    // -------------------------------------------------------------------
    // Helper Methods
    // -------------------------------------------------------------------

    private Payment recordSuccessfulPayment(Order order, String razorpayOrderId, String paymentId, com.razorpay.Payment rzpPayment) {
        String method = rzpPayment != null && rzpPayment.has("method") ? rzpPayment.get("method") : "RAZORPAY";
        return recordSuccessfulPayment(order, razorpayOrderId, paymentId, method);
    }

    private Payment recordSuccessfulPayment(Order order, String razorpayOrderId, String paymentId, String method) {
        Payment payment = paymentRepository.findByRazorpayPaymentId(paymentId)
                .orElseGet(() -> paymentRepository.findByOrderIdAndRazorpayOrderId(order.getId(), razorpayOrderId)
                        .orElse(Payment.builder()
                                .order(order)
                                .razorpayOrderId(razorpayOrderId)
                                .amount(order.getTotalAmount())
                                .currency(razorpayProperties.getCurrency())
                                .build()));

        payment.setRazorpayPaymentId(paymentId);
        payment.setPaymentStatus(PaymentStatus.SUCCESS);
        payment.setPaymentMethod(method);
        payment.setSignatureVerified(true);
        payment.setCapturedAt(LocalDateTime.now());
        payment.setFailureReason(null);

        return paymentRepository.save(payment);
    }

    private void recordFailedPayment(Order order, String razorpayOrderId, String paymentId, String reason) {
        Payment payment = Payment.builder()
                .order(order)
                .razorpayOrderId(razorpayOrderId)
                .razorpayPaymentId(paymentId)
                .amount(order.getTotalAmount())
                .currency(razorpayProperties.getCurrency())
                .paymentStatus(PaymentStatus.FAILED)
                .paymentMethod("RAZORPAY")
                .signatureVerified(false)
                .failureReason(reason)
                .build();
        paymentRepository.save(payment);
    }

    private void verifyOrderAccess(Order order, User user) {
        if (user.getRole() == Role.ADMIN) {
            return;
        }
        if (!order.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("Access Denied: You do not have permission to pay for or view this order.");
        }
    }
}

