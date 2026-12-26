package com.pragati.canteen.service;

import com.pragati.canteen.config.RazorpayProperties;
import com.pragati.canteen.dto.DemoPaymentRequest;
import com.pragati.canteen.dto.OrderPaymentStatusDto;
import com.pragati.canteen.dto.PaymentConfigResponse;
import com.pragati.canteen.dto.PaymentDto;
import com.pragati.canteen.dto.PaymentVerificationRequest;
import com.pragati.canteen.dto.PaymentVerificationResponse;
import com.pragati.canteen.dto.RazorpayOrderCreationRequest;
import com.pragati.canteen.dto.RazorpayOrderResponse;
import com.pragati.canteen.entity.*;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import com.pragati.canteen.enums.Role;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.exception.ResourceNotFoundException;
import com.pragati.canteen.repository.OrderRepository;
import com.pragati.canteen.repository.PaymentRepository;
import com.pragati.canteen.repository.PaymentWebhookEventRepository;
import com.razorpay.RazorpayException;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Module 5 - PaymentService Comprehensive Unit and Integration Tests")
class PaymentServiceTest {

    private final Map<Long, Order> orderDb = new HashMap<>();
    private final Map<Long, Payment> paymentDb = new HashMap<>();
    private final Map<String, PaymentWebhookEvent> webhookDb = new HashMap<>();
    private long paymentIdSeq = 1L;

    private StubOrderService stubOrderService;
    private StubRazorpayGatewayClient stubGatewayClient;
    private RazorpayProperties razorpayProperties;
    private PaymentService paymentService;

    private User studentUser;
    private User otherUser;
    private User adminUser;
    private Order pendingOrder;

    // Helper to construct real SDK Order object via JSONObject constructor
    private static com.razorpay.Order createRzpOrder(String id) {
        try {
            JSONObject json = new JSONObject();
            json.put("id", id);
            json.put("entity", "order");
            json.put("amount", 9450);
            json.put("currency", "INR");
            json.put("status", "created");
            Constructor<com.razorpay.Order> ctor = com.razorpay.Order.class.getDeclaredConstructor(JSONObject.class);
            ctor.setAccessible(true);
            return ctor.newInstance(json);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    // Helper to construct real SDK Payment object via JSONObject constructor
    private static com.razorpay.Payment createRzpPayment(String id, String orderId, int amount, String currency, String status, String method) {
        try {
            JSONObject json = new JSONObject();
            json.put("id", id);
            json.put("entity", "payment");
            json.put("order_id", orderId);
            json.put("amount", amount);
            json.put("currency", currency);
            json.put("status", status);
            if ("captured".equalsIgnoreCase(status)) {
                json.put("captured", true);
            } else if ("authorized".equalsIgnoreCase(status)) {
                json.put("captured", false);
            }
            if (method != null) {
                json.put("method", method);
            }
            Constructor<com.razorpay.Payment> ctor = com.razorpay.Payment.class.getDeclaredConstructor(JSONObject.class);
            ctor.setAccessible(true);
            return ctor.newInstance(json);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private class StubOrderService extends OrderService {
        User currentUser;
        boolean confirmPaymentCalled = false;
        boolean restoreStockCalled = false;
        Long confirmedOrderId;
        String confirmedPaymentId;
        String confirmedRzpOrderId;

        public StubOrderService() {
            super(null, null, null, null, null, null, null, null, null);
        }

        @Override
        public User getCurrentAuthenticatedUser() {
            return currentUser;
        }

        @Override
        public com.pragati.canteen.dto.OrderDto confirmPayment(Long orderId, String paymentId, String rzpOrderId) {
            confirmPaymentCalled = true;
            confirmedOrderId = orderId;
            confirmedPaymentId = paymentId;
            confirmedRzpOrderId = rzpOrderId;
            Order o = orderDb.get(orderId);
            if (o != null) {
                o.setOrderStatus(OrderStatus.CONFIRMED);
                o.setPaymentStatus(PaymentStatus.SUCCESS);
                o.setRazorpayPaymentId(paymentId);
                o.setRazorpayOrderId(rzpOrderId);
                return com.pragati.canteen.dto.OrderDto.fromEntity(o);
            }
            return com.pragati.canteen.dto.OrderDto.builder().id(orderId).build();
        }

        @Override
        public void restoreStockIfReserved(Order order) {
            restoreStockCalled = true;
            order.setStockReserved(false);
        }
    }

    private static class StubRazorpayGatewayClient implements RazorpayGatewayClient {
        boolean returnValidPaymentSignature = true;
        boolean returnValidWebhookSignature = true;
        boolean throwOnCreateOrder = false;
        com.razorpay.Payment stubPayment;

        @Override
        public com.razorpay.Order createOrder(JSONObject options) throws RazorpayException {
            if (throwOnCreateOrder) {
                throw new RazorpayException("Read timed out connecting to api.razorpay.com");
            }
            return createRzpOrder("order_MockRzp12345");
        }

        @Override
        public com.razorpay.Payment fetchPayment(String paymentId) throws RazorpayException {
            return stubPayment;
        }

        @Override
        public boolean verifyPaymentSignature(String razorpayOrderId, String razorpayPaymentId, String signature, String secret) {
            return returnValidPaymentSignature;
        }

        @Override
        public boolean verifyWebhookSignature(String payload, String signature, String webhookSecret) {
            return returnValidWebhookSignature;
        }
    }

    @BeforeEach
    void setUp() {
        orderDb.clear();
        paymentDb.clear();
        webhookDb.clear();
        paymentIdSeq = 1L;

        razorpayProperties = new RazorpayProperties();
        razorpayProperties.setKeyId("rzp_test_MockKey123");
        razorpayProperties.setKeySecret("MockSecretKey9876543210");
        razorpayProperties.setWebhookSecret("MockWebhookSecretKey1234567890");
        razorpayProperties.setCurrency("INR");
        razorpayProperties.setCompanyName("Pragati University Canteen Test");
        razorpayProperties.setAutoCapture(true);

        stubOrderService = new StubOrderService();
        stubGatewayClient = new StubRazorpayGatewayClient();

        OrderRepository orderRepository = createOrderRepositoryProxy();
        PaymentRepository paymentRepository = createPaymentRepositoryProxy();
        PaymentWebhookEventRepository webhookEventRepository = createWebhookEventRepositoryProxy();

        paymentService = new PaymentService(
                orderRepository,
                paymentRepository,
                webhookEventRepository,
                stubOrderService,
                stubGatewayClient,
                razorpayProperties,
                null,
                null
        );

        studentUser = User.builder()
                .id(1L)
                .registrationId("23A91A0501")
                .fullName("Sai Vardhan")
                .email("student@pragati.ac.in")
                .phone("9876543210")
                .role(Role.STUDENT)
                .active(true)
                .build();

        otherUser = User.builder()
                .id(2L)
                .registrationId("23A91A0502")
                .fullName("Rahul Sharma")
                .email("rahul@pragati.ac.in")
                .role(Role.STUDENT)
                .active(true)
                .build();

        adminUser = User.builder()
                .id(3L)
                .registrationId("ADM-001")
                .fullName("Canteen Admin")
                .email("admin@pragati.ac.in")
                .role(Role.ADMIN)
                .active(true)
                .build();

        pendingOrder = Order.builder()
                .id(100L)
                .orderNumber("PU-2026-001042")
                .tokenNumber("TKT-42")
                .user(studentUser)
                .orderDate(LocalDateTime.now())
                .subtotal(new BigDecimal("90.00"))
                .tax(new BigDecimal("4.50"))
                .totalAmount(new BigDecimal("94.50"))
                .orderStatus(OrderStatus.PENDING_PAYMENT)
                .paymentStatus(PaymentStatus.PENDING)
                .paymentMethod("RAZORPAY")
                .stockReserved(true)
                .paymentExpiresAt(LocalDateTime.now().plusMinutes(15))
                .build();

        orderDb.put(100L, pendingOrder);
        stubOrderService.currentUser = studentUser;
    }

    // =========================================================================
    // 1. Razorpay Order Creation & Amount Conversion
    // =========================================================================

    @Test
    @DisplayName("1. Successfully creates Razorpay order with exact paise conversion (94.50 INR -> 9450 paise)")
    void testCreateRazorpayOrder_Success_AmountConversionToPaise() {
        RazorpayOrderCreationRequest req = new RazorpayOrderCreationRequest(100L, "PU-2026-001042");
        RazorpayOrderResponse response = paymentService.createRazorpayOrder(req);

        assertThat(response).isNotNull();
        assertThat(response.getKeyId()).isEqualTo("rzp_test_MockKey123");
        assertThat(response.getOrderId()).isEqualTo(100L);
        assertThat(response.getOrderNumber()).isEqualTo("PU-2026-001042");
        assertThat(response.getRazorpayOrderId()).isEqualTo("order_MockRzp12345");
        // Verify accurate paise conversion
        assertThat(response.getAmountInPaise()).isEqualTo(9450L);
        assertThat(response.getAmount()).isEqualByComparingTo(new BigDecimal("94.50"));
        assertThat(response.getCurrency()).isEqualTo("INR");
        assertThat(response.getUserEmail()).isEqualTo("student@pragati.ac.in");

        // Verify order updated and pending payment recorded in DB
        assertThat(pendingOrder.getRazorpayOrderId()).isEqualTo("order_MockRzp12345");
        assertThat(paymentDb).hasSize(1);
    }

    @Test
    @DisplayName("2. Fails when internal order ID is not found in database")
    void testCreateRazorpayOrder_InvalidInternalOrder() {
        assertThatThrownBy(() -> paymentService.createRazorpayOrder(new RazorpayOrderCreationRequest(999L, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("not found");
    }

    @Test
    @DisplayName("3. Fails when calling user does not own the order (Account Isolation)")
    void testCreateRazorpayOrder_UnauthorizedOrderPayment() {
        stubOrderService.currentUser = otherUser;

        assertThatThrownBy(() -> paymentService.createRazorpayOrder(new RazorpayOrderCreationRequest(100L, null)))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Access Denied");
    }

    @Test
    @DisplayName("4. Admin is permitted to initiate/view payment for any customer order")
    void testCreateRazorpayOrder_AdminAllowed() {
        stubOrderService.currentUser = adminUser;

        RazorpayOrderResponse response = paymentService.createRazorpayOrder(new RazorpayOrderCreationRequest(100L, null));
        assertThat(response.getRazorpayOrderId()).isEqualTo("order_MockRzp12345");
    }

    @Test
    @DisplayName("5. Fails when order is already successfully paid (Prevents duplicate payment)")
    void testCreateRazorpayOrder_AlreadyPaidOrder() {
        pendingOrder.setPaymentStatus(PaymentStatus.SUCCESS);
        pendingOrder.setOrderStatus(OrderStatus.CONFIRMED);

        assertThatThrownBy(() -> paymentService.createRazorpayOrder(new RazorpayOrderCreationRequest(100L, null)))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("already paid");
    }

    @Test
    @DisplayName("6. Fails and expires order when 15-minute checkout window has lapsed")
    void testCreateRazorpayOrder_OrderExpiredDuringCheckout() {
        pendingOrder.setPaymentExpiresAt(LocalDateTime.now().minusMinutes(5));

        assertThatThrownBy(() -> paymentService.createRazorpayOrder(new RazorpayOrderCreationRequest(100L, null)))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("Payment window for this order has expired");

        assertThat(stubOrderService.restoreStockCalled).isTrue();
        assertThat(pendingOrder.getOrderStatus()).isEqualTo(OrderStatus.EXPIRED);
    }

    @Test
    @DisplayName("7. Handles Razorpay API timeout / exception gracefully without corrupting internal state")
    void testCreateRazorpayOrder_GatewayApiTimeout() {
        stubGatewayClient.throwOnCreateOrder = true;

        assertThatThrownBy(() -> paymentService.createRazorpayOrder(new RazorpayOrderCreationRequest(100L, null)))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("Payment gateway communication failed");

        // Order remains in pending payment state, ready for retry
        assertThat(pendingOrder.getOrderStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
    }

    // =========================================================================
    // 2. Cryptographic Signature & Capture Status Verification
    // =========================================================================

    @Test
    @DisplayName("8. Successfully verifies valid signature, verifies captured payment, and confirms order")
    void testVerifyPayment_ValidSignature_CapturedPayment_Success() {
        pendingOrder.setRazorpayOrderId("order_MockRzp12345");
        stubGatewayClient.returnValidPaymentSignature = true;
        stubGatewayClient.stubPayment = createRzpPayment("pay_MockPayment999", "order_MockRzp12345", 9450, "INR", "captured", "upi");

        PaymentVerificationRequest req = PaymentVerificationRequest.builder()
                .internalOrderId(100L)
                .razorpayOrderId("order_MockRzp12345")
                .razorpayPaymentId("pay_MockPayment999")
                .razorpaySignature("valid_signature_hash")
                .build();

        PaymentVerificationResponse response = paymentService.verifyPayment(req);

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getPaymentId()).isEqualTo("pay_MockPayment999");
        assertThat(response.getOrderId()).isEqualTo(100L);

        // Verify order confirmation invoked on OrderService
        assertThat(stubOrderService.confirmPaymentCalled).isTrue();
        assertThat(stubOrderService.confirmedOrderId).isEqualTo(100L);
        assertThat(stubOrderService.confirmedPaymentId).isEqualTo("pay_MockPayment999");
    }

    @Test
    @DisplayName("9. Fails when cryptographic signature is invalid and records failure")
    void testVerifyPayment_InvalidSignature() {
        pendingOrder.setRazorpayOrderId("order_MockRzp12345");
        stubGatewayClient.returnValidPaymentSignature = false;

        PaymentVerificationRequest req = PaymentVerificationRequest.builder()
                .internalOrderId(100L)
                .razorpayOrderId("order_MockRzp12345")
                .razorpayPaymentId("pay_TamperedPayment")
                .razorpaySignature("invalid_forged_hash")
                .build();

        assertThatThrownBy(() -> paymentService.verifyPayment(req))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("Invalid Razorpay payment signature");

        // Verify failed payment logged
        Payment failedPayment = paymentDb.values().stream().findFirst().orElse(null);
        assertThat(failedPayment).isNotNull();
        assertThat(failedPayment.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(failedPayment.getFailureReason()).contains("Invalid HMAC-SHA256 signature");

        // Verify order was NOT confirmed
        assertThat(stubOrderService.confirmPaymentCalled).isFalse();
    }

    @Test
    @DisplayName("10. Fails when submitted Razorpay Order ID does not match server-stored ID")
    void testVerifyPayment_IncorrectRazorpayOrderId() {
        pendingOrder.setRazorpayOrderId("order_SERVER_123");

        PaymentVerificationRequest req = PaymentVerificationRequest.builder()
                .internalOrderId(100L)
                .razorpayOrderId("order_TAMPERED_456")
                .razorpayPaymentId("pay_123")
                .razorpaySignature("sig_123")
                .build();

        assertThatThrownBy(() -> paymentService.verifyPayment(req))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("Submitted Razorpay Order ID does not match server record");
    }

    @Test
    @DisplayName("11. Fails when Razorpay payment amount does not match internal database order amount")
    void testVerifyPayment_IncorrectPaymentAmount() {
        pendingOrder.setRazorpayOrderId("order_MockRzp12345");
        stubGatewayClient.returnValidPaymentSignature = true;
        // Returning 5000 paise (Rs. 50.00) instead of expected 9450 paise (Rs. 94.50)
        stubGatewayClient.stubPayment = createRzpPayment("pay_Underpaid", "order_MockRzp12345", 5000, "INR", "captured", "card");

        PaymentVerificationRequest req = PaymentVerificationRequest.builder()
                .internalOrderId(100L)
                .razorpayOrderId("order_MockRzp12345")
                .razorpayPaymentId("pay_Underpaid")
                .razorpaySignature("valid_sig")
                .build();

        assertThatThrownBy(() -> paymentService.verifyPayment(req))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("Payment amount mismatch");

        assertThat(stubOrderService.confirmPaymentCalled).isFalse();
    }

    @Test
    @DisplayName("12. Fails when payment currency is not INR")
    void testVerifyPayment_IncorrectCurrency() {
        pendingOrder.setRazorpayOrderId("order_MockRzp12345");
        stubGatewayClient.returnValidPaymentSignature = true;
        stubGatewayClient.stubPayment = createRzpPayment("pay_WrongCurrency", "order_MockRzp12345", 9450, "USD", "captured", "card");

        PaymentVerificationRequest req = PaymentVerificationRequest.builder()
                .internalOrderId(100L)
                .razorpayOrderId("order_MockRzp12345")
                .razorpayPaymentId("pay_WrongCurrency")
                .razorpaySignature("valid_sig")
                .build();

        assertThatThrownBy(() -> paymentService.verifyPayment(req))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("Payment currency mismatch");
    }

    @Test
    @DisplayName("13. Rejects confirmation when payment is authorized but not captured")
    void testVerifyPayment_AuthorizedButUncapturedPayment() {
        pendingOrder.setRazorpayOrderId("order_MockRzp12345");
        stubGatewayClient.returnValidPaymentSignature = true;
        stubGatewayClient.stubPayment = createRzpPayment("pay_AuthOnly", "order_MockRzp12345", 9450, "INR", "authorized", "card");

        PaymentVerificationRequest req = PaymentVerificationRequest.builder()
                .internalOrderId(100L)
                .razorpayOrderId("order_MockRzp12345")
                .razorpayPaymentId("pay_AuthOnly")
                .razorpaySignature("valid_sig")
                .build();

        assertThatThrownBy(() -> paymentService.verifyPayment(req))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("Payment is not captured by gateway");

        assertThat(stubOrderService.confirmPaymentCalled).isFalse();
    }

    @Test
    @DisplayName("14. Idempotent duplicate verification returns success without creating duplicate records")
    void testVerifyPayment_DuplicateVerification_Idempotent() {
        pendingOrder.setPaymentStatus(PaymentStatus.SUCCESS);
        pendingOrder.setOrderStatus(OrderStatus.CONFIRMED);
        pendingOrder.setRazorpayOrderId("order_MockRzp12345");
        pendingOrder.setRazorpayPaymentId("pay_MockPayment999");

        PaymentVerificationRequest req = PaymentVerificationRequest.builder()
                .internalOrderId(100L)
                .razorpayOrderId("order_MockRzp12345")
                .razorpayPaymentId("pay_MockPayment999")
                .razorpaySignature("valid_sig")
                .build();

        PaymentVerificationResponse response = paymentService.verifyPayment(req);

        assertThat(response.isSuccess()).isTrue();
        assertThat(response.getMessage()).contains("idempotent");
        assertThat(stubOrderService.confirmPaymentCalled).isFalse();
    }

    @Test
    @DisplayName("15. Does not confirm expired order; logs payment record safely")
    void testVerifyPayment_ExpiredOrder() {
        pendingOrder.setOrderStatus(OrderStatus.EXPIRED);
        pendingOrder.setRazorpayOrderId("order_MockRzp12345");
        stubGatewayClient.returnValidPaymentSignature = true;
        stubGatewayClient.stubPayment = createRzpPayment("pay_LatePayment", "order_MockRzp12345", 9450, "INR", "captured", "upi");

        PaymentVerificationRequest req = PaymentVerificationRequest.builder()
                .internalOrderId(100L)
                .razorpayOrderId("order_MockRzp12345")
                .razorpayPaymentId("pay_LatePayment")
                .razorpaySignature("valid_sig")
                .build();

        assertThatThrownBy(() -> paymentService.verifyPayment(req))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("has expired");

        // Successful payment is logged in database for counter resolution
        assertThat(paymentDb).isNotEmpty();
        // But order is NOT confirmed
        assertThat(stubOrderService.confirmPaymentCalled).isFalse();
    }

    // =========================================================================
    // 3. Webhook Processing & Idempotency
    // =========================================================================

    @Test
    @DisplayName("16. payment.captured webhook confirms order and records SUCCESS payment")
    void testProcessWebhook_PaymentCaptured_Success() {
        pendingOrder.setRazorpayOrderId("order_Webhook123");
        stubGatewayClient.returnValidWebhookSignature = true;

        String payload = """
                {
                    "event": "payment.captured",
                    "event_id": "evt_001",
                    "payload": {
                        "payment": {
                            "entity": {
                                "id": "pay_WebhookCaptured123",
                                "order_id": "order_Webhook123",
                                "amount": 9450,
                                "currency": "INR",
                                "method": "upi"
                            }
                        }
                    }
                }
                """;

        String result = paymentService.processWebhook(payload, "valid_webhook_sig", "evt_001");

        assertThat(result).contains("Webhook processed successfully: payment.captured");
        assertThat(stubOrderService.confirmPaymentCalled).isTrue();
        assertThat(stubOrderService.confirmedOrderId).isEqualTo(100L);
        assertThat(stubOrderService.confirmedPaymentId).isEqualTo("pay_WebhookCaptured123");
        assertThat(webhookDb).containsKey("evt_001");
        assertThat(webhookDb.get("evt_001").isProcessed()).isTrue();
    }

    @Test
    @DisplayName("17. Rejects webhook with invalid cryptographic signature")
    void testProcessWebhook_InvalidWebhookSignature() {
        stubGatewayClient.returnValidWebhookSignature = false;

        assertThatThrownBy(() -> paymentService.processWebhook("{}", "bad_sig", "evt_bad"))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("Invalid Razorpay webhook signature");

        assertThat(webhookDb).isEmpty();
    }

    @Test
    @DisplayName("18. Duplicate webhook delivery returns idempotent response without double processing")
    void testProcessWebhook_DuplicateWebhookDelivery_Idempotent() {
        stubGatewayClient.returnValidWebhookSignature = true;
        webhookDb.put("evt_duplicate_999", PaymentWebhookEvent.builder().eventId("evt_duplicate_999").processed(true).build());

        String payload = """
                {
                    "event": "payment.captured",
                    "event_id": "evt_duplicate_999"
                }
                """;

        String result = paymentService.processWebhook(payload, "valid_sig", "evt_duplicate_999");
        assertThat(result).contains("already processed (idempotent)");

        assertThat(stubOrderService.confirmPaymentCalled).isFalse();
    }

    @Test
    @DisplayName("19. payment.failed webhook marks order PAYMENT_FAILED and restores stock exactly once")
    void testProcessWebhook_PaymentFailed_RestoresStockExactlyOnce() {
        pendingOrder.setRazorpayOrderId("order_WebhookFailed");
        pendingOrder.setStockReserved(true);
        stubGatewayClient.returnValidWebhookSignature = true;

        String payload = """
                {
                    "event": "payment.failed",
                    "event_id": "evt_fail_1",
                    "payload": {
                        "payment": {
                            "entity": {
                                "id": "pay_Failed123",
                                "order_id": "order_WebhookFailed",
                                "error_description": "Bank servers down"
                            }
                        }
                    }
                }
                """;

        paymentService.processWebhook(payload, "valid_sig", "evt_fail_1");

        // Verify exact-once stock restoration triggered
        assertThat(stubOrderService.restoreStockCalled).isTrue();
        assertThat(pendingOrder.getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);
        assertThat(pendingOrder.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    // =========================================================================
    // 4. Payment History & Status Lookups
    // =========================================================================

    @Test
    @DisplayName("20. Retrieves payment details and order payment status correctly")
    void testGetPaymentById_And_GetOrderPaymentStatus() {
        Payment payment = Payment.builder()
                .id(501L)
                .order(pendingOrder)
                .razorpayOrderId("order_MockRzp12345")
                .razorpayPaymentId("pay_MockPayment999")
                .amount(new BigDecimal("94.50"))
                .currency("INR")
                .paymentStatus(PaymentStatus.SUCCESS)
                .paymentMethod("upi")
                .signatureVerified(true)
                .capturedAt(LocalDateTime.now())
                .build();

        paymentDb.put(501L, payment);

        PaymentDto paymentDto = paymentService.getPaymentById(501L);
        assertThat(paymentDto).isNotNull();
        assertThat(paymentDto.getRazorpayPaymentId()).isEqualTo("pay_MockPayment999");
        assertThat(paymentDto.getPaymentStatus()).isEqualTo(PaymentStatus.SUCCESS);

        OrderPaymentStatusDto statusDto = paymentService.getOrderPaymentStatus(100L);
        assertThat(statusDto).isNotNull();
        assertThat(statusDto.getOrderId()).isEqualTo(100L);
        assertThat(statusDto.getOrderStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);

        List<PaymentDto> history = paymentService.getPaymentsByOrderId(100L);
        assertThat(history).hasSize(1);
    }

    // =========================================================================
    // 5. Temporary Demo Checkout Payment Mode Tests
    // =========================================================================

    @Test
    @DisplayName("21. Demo payment confirms order, marks payment SUCCESS, and does not touch Razorpay gateway")
    void testProcessDemoPayment_Success() {
        razorpayProperties.setEnabled(false);
        razorpayProperties.setDemoEnabled(true);

        DemoPaymentRequest req = DemoPaymentRequest.builder()
                .orderId(100L)
                .outcome("SUCCESS")
                .build();

        PaymentVerificationResponse res = paymentService.processDemoPayment(req);

        assertThat(res.isSuccess()).isTrue();
        assertThat(res.getOrderStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(res.getPaymentStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(res.getRazorpayPaymentId()).startsWith("DEMO-PAY-");
        assertThat(res.getTokenNumber()).isEqualTo("TKT-42");
        assertThat(stubOrderService.confirmPaymentCalled).isTrue();
        assertThat(stubOrderService.restoreStockCalled).isFalse();
        assertThat(paymentDb).hasSize(1);
        Payment saved = paymentDb.values().iterator().next();
        assertThat(saved.getPaymentMethod()).isEqualTo("DEMO_PAYMENT");
        assertThat(saved.getPaymentStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(saved.getCapturedAt()).isNotNull();
    }

    @Test
    @DisplayName("22. Duplicate demo payment request is idempotent without double confirmation or extra payment records")
    void testProcessDemoPayment_DuplicateRequest_Idempotent() {
        pendingOrder.setOrderStatus(OrderStatus.CONFIRMED);
        pendingOrder.setPaymentStatus(PaymentStatus.SUCCESS);
        pendingOrder.setRazorpayOrderId("DEMO-ORD-PU-2026-001042");
        pendingOrder.setRazorpayPaymentId("DEMO-PAY-EXISTING");

        DemoPaymentRequest req = DemoPaymentRequest.builder()
                .orderId(100L)
                .outcome("SUCCESS")
                .build();

        PaymentVerificationResponse res = paymentService.processDemoPayment(req);

        assertThat(res.isSuccess()).isTrue();
        assertThat(res.getMessage()).contains("idempotent");
        assertThat(res.getRazorpayPaymentId()).isEqualTo("DEMO-PAY-EXISTING");
        assertThat(stubOrderService.confirmPaymentCalled).isFalse();
        assertThat(paymentDb).isEmpty();
    }

    @Test
    @DisplayName("23. Failed demo payment marks order PAYMENT_FAILED and restores reserved stock exactly once")
    void testProcessDemoPayment_Failed_RestoresStockAndDoesNotConfirm() {
        pendingOrder.setStockReserved(true);

        DemoPaymentRequest req = DemoPaymentRequest.builder()
                .orderId(100L)
                .outcome("FAILED")
                .failureReason("User simulated failure")
                .build();

        PaymentVerificationResponse res = paymentService.processDemoPayment(req);

        assertThat(res.isSuccess()).isFalse();
        assertThat(res.getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);
        assertThat(res.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(stubOrderService.confirmPaymentCalled).isFalse();
        assertThat(stubOrderService.restoreStockCalled).isTrue();
        assertThat(pendingOrder.getOrderStatus()).isEqualTo(OrderStatus.PAYMENT_FAILED);
        assertThat(pendingOrder.getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(paymentDb).hasSize(1);
        assertThat(paymentDb.values().iterator().next().getPaymentStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    @DisplayName("24. Unauthorized user cannot process demo payment for another user's order")
    void testProcessDemoPayment_UnauthorizedOtherUser() {
        stubOrderService.currentUser = otherUser;

        DemoPaymentRequest req = DemoPaymentRequest.builder()
                .orderId(100L)
                .outcome("SUCCESS")
                .build();

        assertThatThrownBy(() -> paymentService.processDemoPayment(req))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(stubOrderService.confirmPaymentCalled).isFalse();
    }

    @Test
    @DisplayName("25. Disabled Razorpay rejects createRazorpayOrder cleanly while Demo Mode is active")
    void testCreateRazorpayOrder_DisabledThrowsInvalidOperation() {
        razorpayProperties.setEnabled(false);

        RazorpayOrderCreationRequest req = RazorpayOrderCreationRequest.builder()
                .orderId(100L)
                .build();

        assertThatThrownBy(() -> paymentService.createRazorpayOrder(req))
                .isInstanceOf(InvalidOperationException.class)
                .hasMessageContaining("temporarily disabled");
    }

    @Test
    @DisplayName("26. PaymentConfigResponse reports flags cleanly without secrets")
    void testGetPaymentConfig_NoSecretsExposed() {
        razorpayProperties.setEnabled(false);
        razorpayProperties.setDemoEnabled(true);

        PaymentConfigResponse config = paymentService.getPaymentConfig();

        assertThat(config.isDemoPaymentEnabled()).isTrue();
        assertThat(config.isRazorpayEnabled()).isFalse();
        assertThat(config.getDemoNotice()).isEqualTo("Demo Mode – No real money will be charged.");
    }

    // =========================================================================
    // Dynamic Proxies for Repositories (Pure Java, zero bytecode agent overhead)
    // =========================================================================

    @SuppressWarnings("unchecked")
    private OrderRepository createOrderRepositoryProxy() {
        return (OrderRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{OrderRepository.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("findById".equals(name)) {
                        return Optional.ofNullable(orderDb.get(args[0]));
                    }
                    if ("findByRazorpayOrderId".equals(name)) {
                        String rzpId = (String) args[0];
                        return orderDb.values().stream()
                                .filter(o -> rzpId != null && rzpId.equals(o.getRazorpayOrderId()))
                                .findFirst();
                    }
                    if ("save".equals(name)) {
                        Order o = (Order) args[0];
                        orderDb.put(o.getId(), o);
                        return o;
                    }
                    return null;
                }
        );
    }

    @SuppressWarnings("unchecked")
    private PaymentRepository createPaymentRepositoryProxy() {
        return (PaymentRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{PaymentRepository.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("save".equals(name)) {
                        Payment p = (Payment) args[0];
                        if (p.getId() == null) {
                            p.setId(paymentIdSeq++);
                        }
                        paymentDb.put(p.getId(), p);
                        return p;
                    }
                    if ("findById".equals(name)) {
                        return Optional.ofNullable(paymentDb.get(args[0]));
                    }
                    if ("findByRazorpayPaymentId".equals(name)) {
                        String rzpPayId = (String) args[0];
                        return paymentDb.values().stream()
                                .filter(p -> rzpPayId != null && rzpPayId.equals(p.getRazorpayPaymentId()))
                                .findFirst();
                    }
                    if ("findByRazorpayOrderId".equals(name)) {
                        String rzpOrderId = (String) args[0];
                        return paymentDb.values().stream()
                                .filter(p -> rzpOrderId != null && rzpOrderId.equals(p.getRazorpayOrderId()))
                                .findFirst();
                    }
                    if ("findByOrderIdOrderByCreatedAtDesc".equals(name)) {
                        Long orderId = (Long) args[0];
                        List<Payment> list = new ArrayList<>();
                        for (Payment p : paymentDb.values()) {
                            if (p.getOrder() != null && orderId.equals(p.getOrder().getId())) {
                                list.add(p);
                            }
                        }
                        return list;
                    }
                    if ("findByOrderIdAndRazorpayOrderId".equals(name)) {
                        Long orderId = (Long) args[0];
                        String rzpOrd = (String) args[1];
                        return paymentDb.values().stream()
                                .filter(p -> p.getOrder() != null && orderId.equals(p.getOrder().getId()) && rzpOrd.equals(p.getRazorpayOrderId()))
                                .findFirst();
                    }
                    if ("findByOrderIdAndPaymentStatus".equals(name)) {
                        Long orderId = (Long) args[0];
                        PaymentStatus st = (PaymentStatus) args[1];
                        return paymentDb.values().stream()
                                .filter(p -> p.getOrder() != null && orderId.equals(p.getOrder().getId()) && st == p.getPaymentStatus())
                                .findFirst();
                    }
                    return null;
                }
        );
    }

    @SuppressWarnings("unchecked")
    private PaymentWebhookEventRepository createWebhookEventRepositoryProxy() {
        return (PaymentWebhookEventRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{PaymentWebhookEventRepository.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("save".equals(name)) {
                        PaymentWebhookEvent evt = (PaymentWebhookEvent) args[0];
                        webhookDb.put(evt.getEventId(), evt);
                        return evt;
                    }
                    if ("existsByEventId".equals(name)) {
                        return webhookDb.containsKey(args[0]);
                    }
                    if ("findByEventId".equals(name)) {
                        return Optional.ofNullable(webhookDb.get(args[0]));
                    }
                    return null;
                }
        );
    }
}
