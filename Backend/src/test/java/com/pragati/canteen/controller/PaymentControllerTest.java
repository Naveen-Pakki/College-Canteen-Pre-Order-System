package com.pragati.canteen.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.pragati.canteen.dto.*;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import com.pragati.canteen.exception.GlobalExceptionHandler;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.StringHttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Module 5 - PaymentController REST API Unit Tests")
class PaymentControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    // Stub service to avoid bytecode agent issues in sandboxed environments
    private static class StubPaymentService extends PaymentService {
        public StubPaymentService() {
            super(null, null, null, null, null, null, null, null);
        }

        @Override
        public PaymentConfigResponse getPaymentConfig() {
            return PaymentConfigResponse.builder()
                    .demoPaymentEnabled(true)
                    .razorpayEnabled(false)
                    .demoNotice("Demo Mode – No real money will be charged.")
                    .build();
        }

        @Override
        public PaymentVerificationResponse processDemoPayment(DemoPaymentRequest request) {
            if ("FAILED".equalsIgnoreCase(request.getOutcome())) {
                return PaymentVerificationResponse.builder()
                        .success(false)
                        .message("Simulated demo failure.")
                        .orderId(request.getOrderId())
                        .orderNumber("PU-2026-001042")
                        .orderStatus(OrderStatus.PAYMENT_FAILED)
                        .paymentStatus(PaymentStatus.FAILED)
                        .build();
            }
            return PaymentVerificationResponse.builder()
                    .success(true)
                    .message("Demo payment processed and order confirmed successfully.")
                    .orderId(request.getOrderId())
                    .orderNumber("PU-2026-001042")
                    .tokenNumber("TKT-42")
                    .razorpayOrderId("DEMO-ORD-PU-2026-001042")
                    .razorpayPaymentId("DEMO-PAY-TEST0001")
                    .amount(new BigDecimal("94.50"))
                    .orderStatus(OrderStatus.CONFIRMED)
                    .paymentStatus(PaymentStatus.SUCCESS)
                    .build();
        }

        @Override
        public RazorpayOrderResponse createRazorpayOrder(RazorpayOrderCreationRequest request) {
            return RazorpayOrderResponse.builder()
                    .keyId("rzp_test_MockKey123")
                    .orderId(request.getOrderId())
                    .orderNumber("PU-2026-001042")
                    .razorpayOrderId("order_TEST_12345")
                    .amountInPaise(9450L)
                    .amount(new BigDecimal("94.50"))
                    .currency("INR")
                    .userEmail("student@pragati.ac.in")
                    .userName("Sai Vardhan")
                    .build();
        }

        @Override
        public PaymentVerificationResponse verifyPayment(PaymentVerificationRequest request) {
            if ("bad_signature".equals(request.getRazorpaySignature())) {
                throw new InvalidOperationException("Invalid Razorpay payment signature.");
            }
            return PaymentVerificationResponse.builder()
                    .success(true)
                    .message("Payment verified and order confirmed successfully.")
                    .orderId(request.getInternalOrderId())
                    .orderNumber("PU-2026-001042")
                    .tokenNumber("TKT-42")
                    .razorpayOrderId(request.getRazorpayOrderId())
                    .razorpayPaymentId(request.getRazorpayPaymentId())
                    .amount(new BigDecimal("94.50"))
                    .orderStatus(OrderStatus.CONFIRMED)
                    .paymentStatus(PaymentStatus.SUCCESS)
                    .build();
        }

        @Override
        public PaymentDto getPaymentById(Long paymentId) {
            return PaymentDto.builder()
                    .id(paymentId)
                    .orderId(100L)
                    .orderNumber("PU-2026-001042")
                    .razorpayOrderId("order_123")
                    .razorpayPaymentId("pay_123")
                    .amount(new BigDecimal("94.50"))
                    .currency("INR")
                    .paymentStatus(PaymentStatus.SUCCESS)
                    .paymentMethod("upi")
                    .signatureVerified(true)
                    .build();
        }

        @Override
        public OrderPaymentStatusDto getOrderPaymentStatus(Long orderId) {
            return OrderPaymentStatusDto.builder()
                    .orderId(orderId)
                    .orderNumber("PU-2026-001042")
                    .orderStatus(OrderStatus.PENDING_PAYMENT)
                    .paymentStatus(PaymentStatus.PENDING)
                    .totalAmount(new BigDecimal("94.50"))
                    .razorpayOrderId("order_123")
                    .paymentExpiresAt(LocalDateTime.now().plusMinutes(14))
                    .isExpired(false)
                    .build();
        }

        @Override
        public List<PaymentDto> getPaymentsByOrderId(Long orderId) {
            return List.of(PaymentDto.builder()
                    .id(1L)
                    .orderId(orderId)
                    .razorpayOrderId("order_123")
                    .razorpayPaymentId("pay_123")
                    .amount(new BigDecimal("94.50"))
                    .paymentStatus(PaymentStatus.SUCCESS)
                    .build());
        }

        @Override
        public String processWebhook(String rawPayload, String signature, String eventIdHeader) {
            return "Webhook processed successfully: payment.captured";
        }
    }

    @BeforeEach
    void setUp() {
        PaymentController controller = new PaymentController(new StubPaymentService());

        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        MappingJackson2HttpMessageConverter jsonConverter = new MappingJackson2HttpMessageConverter(mapper);
        StringHttpMessageConverter stringConverter = new StringHttpMessageConverter(StandardCharsets.UTF_8);

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setMessageConverters(stringConverter, jsonConverter)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("POST /api/payments/create-order returns checkout parameters")
    void testCreateRazorpayOrder_Endpoint() throws Exception {
        RazorpayOrderCreationRequest req = new RazorpayOrderCreationRequest(100L, "PU-2026-001042");

        mockMvc.perform(post("/api/payments/create-order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.keyId").value("rzp_test_MockKey123"))
                .andExpect(jsonPath("$.data.razorpayOrderId").value("order_TEST_12345"))
                .andExpect(jsonPath("$.data.amountInPaise").value(9450));
    }

    @Test
    @DisplayName("POST /api/payments/verify confirms order with valid signature")
    void testVerifyPayment_Endpoint() throws Exception {
        PaymentVerificationRequest req = PaymentVerificationRequest.builder()
                .internalOrderId(100L)
                .razorpayOrderId("order_TEST_12345")
                .razorpayPaymentId("pay_TEST_999")
                .razorpaySignature("valid_signature")
                .build();

        mockMvc.perform(post("/api/payments/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.success").value(true))
                .andExpect(jsonPath("$.data.orderStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.paymentStatus").value("SUCCESS"));
    }

    @Test
    @DisplayName("POST /api/payments/verify returns 400 when signature validation fails")
    void testVerifyPayment_InvalidSignature_Returns400() throws Exception {
        PaymentVerificationRequest req = PaymentVerificationRequest.builder()
                .internalOrderId(100L)
                .razorpayOrderId("order_TEST_12345")
                .razorpayPaymentId("pay_FORGED")
                .razorpaySignature("bad_signature")
                .build();

        mockMvc.perform(post("/api/payments/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"))
                .andExpect(jsonPath("$.message").value("Invalid Razorpay payment signature."));
    }

    @Test
    @DisplayName("GET /api/payments/{id} returns payment details")
    void testGetPaymentById_Endpoint() throws Exception {
        mockMvc.perform(get("/api/payments/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.razorpayPaymentId").value("pay_123"))
                .andExpect(jsonPath("$.data.paymentStatus").value("SUCCESS"));
    }

    @Test
    @DisplayName("GET /api/payments/orders/{orderId}/status returns order payment status")
    void testGetOrderPaymentStatus_Endpoint() throws Exception {
        mockMvc.perform(get("/api/payments/orders/100/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.orderNumber").value("PU-2026-001042"))
                .andExpect(jsonPath("$.data.isExpired").value(false));
    }

    @Test
    @DisplayName("GET /api/payments/order/{orderId} returns payment history list")
    void testGetPaymentsByOrderId_Endpoint() throws Exception {
        mockMvc.perform(get("/api/payments/order/100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data[0].razorpayPaymentId").value("pay_123"));
    }

    @Test
    @DisplayName("POST /api/payments/webhook processes webhook notification")
    void testWebhook_Endpoint() throws Exception {
        String payload = "{\"event\":\"payment.captured\"}";

        mockMvc.perform(post("/api/payments/webhook")
                        .header("X-Razorpay-Signature", "test_sig")
                        .header("X-Razorpay-Event-Id", "evt_123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data").value("Webhook processed successfully: payment.captured"));
    }

    @Test
    @DisplayName("GET /api/payments/config returns demo payment flags")
    void testGetPaymentConfig_Endpoint() throws Exception {
        mockMvc.perform(get("/api/payments/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.demoPaymentEnabled").value(true))
                .andExpect(jsonPath("$.data.razorpayEnabled").value(false))
                .andExpect(jsonPath("$.data.demoNotice").value("Demo Mode – No real money will be charged."));
    }

    @Test
    @DisplayName("POST /api/payments/demo processes successful demo payment")
    void testProcessDemoPayment_Success_Endpoint() throws Exception {
        DemoPaymentRequest req = DemoPaymentRequest.builder()
                .orderId(100L)
                .outcome("SUCCESS")
                .build();

        mockMvc.perform(post("/api/payments/demo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.success").value(true))
                .andExpect(jsonPath("$.data.orderStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.paymentStatus").value("SUCCESS"))
                .andExpect(jsonPath("$.data.tokenNumber").value("TKT-42"));
    }

    @Test
    @DisplayName("POST /api/payments/demo processes failed demo payment without confirming order")
    void testProcessDemoPayment_Failed_Endpoint() throws Exception {
        DemoPaymentRequest req = DemoPaymentRequest.builder()
                .orderId(100L)
                .outcome("FAILED")
                .build();

        mockMvc.perform(post("/api/payments/demo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(false))
                .andExpect(jsonPath("$.data.orderStatus").value("PAYMENT_FAILED"))
                .andExpect(jsonPath("$.data.paymentStatus").value("FAILED"));
    }
}
