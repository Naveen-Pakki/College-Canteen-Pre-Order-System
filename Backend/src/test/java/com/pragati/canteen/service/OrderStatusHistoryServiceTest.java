package com.pragati.canteen.service;

import com.pragati.canteen.config.MailProperties;
import com.pragati.canteen.dto.OrderStatusHistoryDto;
import com.pragati.canteen.dto.OrderStatusUpdateRequest;
import com.pragati.canteen.dto.OrderTrackingDto;
import com.pragati.canteen.entity.*;
import com.pragati.canteen.enums.*;
import com.pragati.canteen.exception.ResourceNotFoundException;
import com.pragati.canteen.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Module 6 - OrderStatusHistoryService & Tracking Integration Tests")
class OrderStatusHistoryServiceTest {

    private OrderStatusHistoryService historyService;
    private OrderService integratedOrderService;
    private NotificationService notificationService;

    private final Map<Long, Order> orderDb = new HashMap<>();
    private final Map<Long, OrderStatusHistory> historyDb = new LinkedHashMap<>();
    private final Map<Long, Notification> notificationDb = new LinkedHashMap<>();
    private final Map<Long, Cart> cartDb = new HashMap<>();
    private final Map<Long, FoodItem> foodDb = new HashMap<>();
    private final Map<String, User> userDb = new HashMap<>();

    private long historyIdSeq = 1L;
    private long notifIdSeq = 1L;
    private long orderIdSeq = 1L;

    private User studentUser;
    private User facultyUser;
    private User adminUser;
    private Order studentOrder;
    private Order facultyOrder;
    private FoodItem allDayFood;

    @BeforeEach
    void setUp() {
        orderDb.clear();
        historyDb.clear();
        notificationDb.clear();
        cartDb.clear();
        foodDb.clear();
        userDb.clear();
        historyIdSeq = 1L;
        notifIdSeq = 1L;
        orderIdSeq = 1L;

        studentUser = User.builder()
                .id(1L)
                .registrationId("23A91A0501")
                .fullName("Sai Vardhan")
                .email("student@pragati.edu.in")
                .role(Role.STUDENT)
                .active(true)
                .build();

        facultyUser = User.builder()
                .id(2L)
                .registrationId("FAC1024")
                .fullName("Dr. S. Prasad")
                .email("faculty@pragati.edu.in")
                .role(Role.FACULTY)
                .active(true)
                .build();

        adminUser = User.builder()
                .id(99L)
                .registrationId("ADMIN001")
                .fullName("Ramesh Babu")
                .email("admin@pragati.edu.in")
                .role(Role.ADMIN)
                .active(true)
                .build();

        userDb.put("23a91a0501", studentUser);
        userDb.put("fac1024", facultyUser);
        userDb.put("admin001", adminUser);

        FoodCategory cat = FoodCategory.builder().id(1L).categoryName("Beverages").active(true).build();
        allDayFood = FoodItem.builder()
                .id(201L)
                .foodName("Masala Tea")
                .category(cat)
                .price(new BigDecimal("20.00"))
                .availableStock(50)
                .active(true)
                .availableToday(true)
                .mealType(MealType.ALL_DAY)
                .build();
        foodDb.put(201L, allDayFood);

        studentOrder = Order.builder()
                .id(10L)
                .orderNumber("PU-2026-100001")
                .tokenNumber("TKT-11")
                .user(studentUser)
                .orderDate(LocalDateTime.now().minusMinutes(10))
                .subtotal(new BigDecimal("40.00"))
                .tax(new BigDecimal("2.00"))
                .totalAmount(new BigDecimal("42.00"))
                .orderStatus(OrderStatus.PENDING_PAYMENT)
                .paymentStatus(PaymentStatus.PENDING)
                .paymentMethod("RAZORPAY")
                .stockReserved(true)
                .build();
        studentOrder.addItem(OrderItem.builder()
                .id(1L)
                .foodItem(allDayFood)
                .foodNameSnapshot("Masala Tea")
                .categoryNameSnapshot("Beverages")
                .unitPriceSnapshot(new BigDecimal("20.00"))
                .quantity(2)
                .itemSubtotal(new BigDecimal("40.00"))
                .build());

        facultyOrder = Order.builder()
                .id(20L)
                .orderNumber("PU-2026-200002")
                .tokenNumber("TKT-12")
                .user(facultyUser)
                .orderDate(LocalDateTime.now().minusMinutes(5))
                .subtotal(new BigDecimal("20.00"))
                .tax(new BigDecimal("1.00"))
                .totalAmount(new BigDecimal("21.00"))
                .orderStatus(OrderStatus.CONFIRMED)
                .paymentStatus(PaymentStatus.SUCCESS)
                .paymentMethod("RAZORPAY")
                .stockReserved(true)
                .build();

        orderDb.put(10L, studentOrder);
        orderDb.put(20L, facultyOrder);

        OrderStatusHistoryRepository historyRepo = createHistoryRepositoryProxy();
        OrderRepository orderRepo = createOrderRepositoryProxy();
        UserRepository userRepo = createUserRepositoryProxy();
        NotificationRepository notifRepo = createNotificationRepositoryProxy();

        MailProperties mailProperties = new MailProperties();
        mailProperties.setEnabled(false);
        EmailNotificationService emailService = new EmailNotificationService(createNoOpMailProvider(), mailProperties);

        historyService = new OrderStatusHistoryService(historyRepo, orderRepo, userRepo);
        notificationService = new NotificationService(notifRepo, userRepo, emailService);

        CanteenBusinessRuleService ruleService = new CanteenBusinessRuleService() {
            @Override
            public boolean isWindowOpen(MealType mealType) {
                return true;
            }

            @Override
            public String getScheduleMessage(MealType mealType) {
                return "Open";
            }
        };

        integratedOrderService = new OrderService(
                orderRepo,
                createOrderItemRepositoryProxy(),
                createCartRepositoryProxy(),
                createFoodItemRepositoryProxy(),
                userRepo,
                ruleService,
                new OrderLifecycleValidator(),
                historyService,
                notificationService
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void setAuthenticatedUser(String username) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(username, "N/A", List.of())
        );
    }

    @Test
    @DisplayName("Student can track their own order and view timeline, items, ticket, and stage progress")
    void testStudentOrderTracking_Success() {
        historyService.recordStatusChange(studentOrder, null, OrderStatus.PENDING_PAYMENT, "23A91A0501", "STUDENT", "Order placed");
        historyService.recordStatusChange(studentOrder, OrderStatus.PENDING_PAYMENT, OrderStatus.CONFIRMED, "PAYMENT_GATEWAY", "SYSTEM", "Paid");
        studentOrder.setOrderStatus(OrderStatus.CONFIRMED);
        studentOrder.setPaymentStatus(PaymentStatus.SUCCESS);

        setAuthenticatedUser("23A91A0501");
        OrderTrackingDto tracking = historyService.getOrderTracking(10L);

        assertThat(tracking.getOrderId()).isEqualTo(10L);
        assertThat(tracking.getOrderNumber()).isEqualTo("PU-2026-100001");
        assertThat(tracking.getTokenNumber()).isEqualTo("TKT-11");
        assertThat(tracking.getOrderStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(tracking.getPaymentStatus()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(tracking.getTotalAmount()).isEqualByComparingTo("42.00");
        assertThat(tracking.getItems()).hasSize(1);
        assertThat(tracking.getDigitalTicket()).isNotNull();
        assertThat(tracking.getDigitalTicket().getVerificationHash()).isNotBlank();
        assertThat(tracking.getTimeline()).hasSize(2);
        assertThat(tracking.getRecommendedPollingIntervalSeconds()).isEqualTo(5);
        assertThat(tracking.getStageProgress()).hasSize(4);
        assertThat(tracking.getStageProgress().get(0).isCurrent()).isTrue();
    }

    @Test
    @DisplayName("Faculty can track their own order and timeline cleanly")
    void testFacultyOrderTracking_Success() {
        historyService.recordStatusChange(facultyOrder, OrderStatus.PENDING_PAYMENT, OrderStatus.CONFIRMED, "FAC1024", "FACULTY", "Verified");

        setAuthenticatedUser("FAC1024");
        OrderTrackingDto tracking = historyService.getOrderTracking(20L);
        List<OrderStatusHistoryDto> timeline = historyService.getOrderTimeline(20L);

        assertThat(tracking.getUserRegistrationId()).isEqualTo("FAC1024");
        assertThat(tracking.getUserRole()).isEqualTo("FACULTY");
        assertThat(timeline).hasSize(1);
        assertThat(timeline.get(0).getNewStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    @DisplayName("Student cannot view another user's tracking or timeline (Account Isolation)")
    void testCrossUserTracking_RejectedWithAccessDenied() {
        setAuthenticatedUser("23A91A0501");

        assertThatThrownBy(() -> historyService.getOrderTracking(20L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Access Denied");

        assertThatThrownBy(() -> historyService.getOrderTimeline(20L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Access Denied");
    }

    @Test
    @DisplayName("Admin can view tracking and timeline for any campus order")
    void testAdminCanViewAnyOrderTracking() {
        historyService.recordStatusChange(studentOrder, null, OrderStatus.PENDING_PAYMENT, "23A91A0501", "STUDENT", "Placed");
        setAuthenticatedUser("ADMIN001");

        OrderTrackingDto tracking = historyService.getOrderTracking(10L);
        assertThat(tracking.getOrderNumber()).isEqualTo("PU-2026-100001");
    }

    @Test
    @DisplayName("Tracking non-existent order throws ResourceNotFoundException")
    void testTrackingUnknownOrder_ThrowsNotFound() {
        setAuthenticatedUser("23A91A0501");

        assertThatThrownBy(() -> historyService.getOrderTracking(9999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("End-to-end lifecycle updates record full status history and create distinct notifications without duplicates")
    void testIntegratedLifecycleRecordsHistoryAndNotifications() {
        // 1. Place order as student
        setAuthenticatedUser("23A91A0501");
        Cart cart = Cart.builder().id(1L).user(studentUser).items(new ArrayList<>()).build();
        cart.addItem(CartItem.builder().id(1L).foodItem(allDayFood).quantity(2).build());
        cartDb.put(1L, cart);

        var placed = integratedOrderService.placeOrder(new com.pragati.canteen.dto.OrderPlacementRequest());
        Long newOrderId = placed.getId();

        // 2. Confirm payment (twice to verify no duplicate notification)
        integratedOrderService.confirmPayment(newOrderId, "pay_Live001", "order_Live001");
        integratedOrderService.confirmPayment(newOrderId, "pay_Live001", "order_Live001");

        // 3. Admin advances PREPARING -> READY_FOR_PICKUP -> COMPLETED
        setAuthenticatedUser("ADMIN001");
        integratedOrderService.updateOrderStatusByAdmin(newOrderId,
                OrderStatusUpdateRequest.builder().orderStatus(OrderStatus.PREPARING).adminNote("Chef cooking").build());
        integratedOrderService.updateOrderStatusByAdmin(newOrderId,
                OrderStatusUpdateRequest.builder().orderStatus(OrderStatus.READY_FOR_PICKUP).adminNote("Packed").build());
        integratedOrderService.updateOrderStatusByAdmin(newOrderId,
                OrderStatusUpdateRequest.builder().orderStatus(OrderStatus.COMPLETED).adminNote("Handed over").build());

        // 4. Verify timeline as student
        setAuthenticatedUser("23A91A0501");
        OrderTrackingDto tracking = historyService.getOrderTracking(newOrderId);
        assertThat(tracking.getTimeline()).hasSize(5);
        assertThat(tracking.getTimeline().stream().map(OrderStatusHistoryDto::getNewStatus))
                .containsExactly(
                        OrderStatus.PENDING_PAYMENT,
                        OrderStatus.CONFIRMED,
                        OrderStatus.PREPARING,
                        OrderStatus.READY_FOR_PICKUP,
                        OrderStatus.COMPLETED
                );
        assertThat(tracking.getTimeline().get(2).getChangedBy()).isEqualTo("ADMIN001");
        assertThat(tracking.getRecommendedPollingIntervalSeconds()).isZero();

        // 5. Verify 5 unique notifications were generated (PAYMENT_SUCCESS, CONFIRMED, PREPARING, READY, COMPLETED)
        var userNotifications = notificationService.getUserNotifications();
        assertThat(userNotifications).hasSize(5);
        assertThat(userNotifications.stream().map(n -> n.getNotificationType()))
                .containsExactlyInAnyOrder(
                        NotificationType.PAYMENT_SUCCESS,
                        NotificationType.ORDER_CONFIRMED,
                        NotificationType.ORDER_PREPARING,
                        NotificationType.ORDER_READY,
                        NotificationType.ORDER_COMPLETED
                );
    }

    // =========================================================================
    // Proxy Helpers
    // =========================================================================

    @SuppressWarnings("unchecked")
    private OrderStatusHistoryRepository createHistoryRepositoryProxy() {
        return (OrderStatusHistoryRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{OrderStatusHistoryRepository.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("save".equals(name)) {
                        OrderStatusHistory h = (OrderStatusHistory) args[0];
                        if (h.getId() == null) h.setId(historyIdSeq++);
                        if (h.getChangedAt() == null) h.setChangedAt(LocalDateTime.now());
                        historyDb.put(h.getId(), h);
                        return h;
                    }
                    if ("findByOrderIdOrderByChangedAtAscIdAsc".equals(name)) {
                        Long orderId = (Long) args[0];
                        List<OrderStatusHistory> list = new ArrayList<>();
                        for (OrderStatusHistory h : historyDb.values()) {
                            if (h.getOrder() != null && orderId.equals(h.getOrder().getId())) {
                                list.add(h);
                            }
                        }
                        list.sort(Comparator.comparing(OrderStatusHistory::getChangedAt).thenComparing(OrderStatusHistory::getId));
                        return list;
                    }
                    return null;
                }
        );
    }

    @SuppressWarnings("unchecked")
    private NotificationRepository createNotificationRepositoryProxy() {
        return (NotificationRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{NotificationRepository.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("save".equals(name)) {
                        Notification n = (Notification) args[0];
                        if (n.getId() == null) n.setId(notifIdSeq++);
                        if (n.getCreatedAt() == null) n.setCreatedAt(LocalDateTime.now());
                        notificationDb.put(n.getId(), n);
                        return n;
                    }
                    if ("existsByUserIdAndOrderIdAndNotificationType".equals(name)) {
                        Long uid = (Long) args[0];
                        Long oid = (Long) args[1];
                        NotificationType type = (NotificationType) args[2];
                        return notificationDb.values().stream().anyMatch(n ->
                                n.getUser() != null && uid.equals(n.getUser().getId()) &&
                                n.getOrder() != null && oid.equals(n.getOrder().getId()) &&
                                type == n.getNotificationType()
                        );
                    }
                    if ("findByUserIdOrderByCreatedAtDescIdDesc".equals(name)) {
                        Long uid = (Long) args[0];
                        return notificationDb.values().stream()
                                .filter(n -> n.getUser() != null && uid.equals(n.getUser().getId()))
                                .sorted(Comparator.comparing(Notification::getId).reversed())
                                .toList();
                    }
                    return null;
                }
        );
    }

    @SuppressWarnings("unchecked")
    private OrderRepository createOrderRepositoryProxy() {
        return (OrderRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{OrderRepository.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("save".equals(name)) {
                        Order o = (Order) args[0];
                        if (o.getId() == null) o.setId(orderIdSeq++);
                        orderDb.put(o.getId(), o);
                        return o;
                    }
                    if ("findById".equals(name)) return Optional.ofNullable(orderDb.get(args[0]));
                    if ("findByOrderNumber".equals(name)) {
                        String num = (String) args[0];
                        return orderDb.values().stream().filter(o -> num.equals(o.getOrderNumber())).findFirst();
                    }
                    if ("countByOrderDateBetween".equals(name)) return (long) orderDb.size();
                    return null;
                }
        );
    }

    @SuppressWarnings("unchecked")
    private UserRepository createUserRepositoryProxy() {
        return (UserRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{UserRepository.class},
                (proxy, method, args) -> {
                    if ("findByRegistrationIdIgnoreCaseOrEmailIgnoreCase".equals(method.getName())) {
                        return Optional.ofNullable(userDb.get(((String) args[0]).toLowerCase()));
                    }
                    return null;
                }
        );
    }

    @SuppressWarnings("unchecked")
    private OrderItemRepository createOrderItemRepositoryProxy() {
        return (OrderItemRepository) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{OrderItemRepository.class}, (p, m, a) -> null);
    }

    @SuppressWarnings("unchecked")
    private CartRepository createCartRepositoryProxy() {
        return (CartRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{CartRepository.class},
                (p, m, a) -> {
                    if ("findByUserId".equals(m.getName())) {
                        Long uid = (Long) a[0];
                        return cartDb.values().stream().filter(c -> c.getUser().getId().equals(uid)).findFirst();
                    }
                    if ("save".equals(m.getName())) return a[0];
                    return null;
                }
        );
    }

    @SuppressWarnings("unchecked")
    private FoodItemRepository createFoodItemRepositoryProxy() {
        return (FoodItemRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{FoodItemRepository.class},
                (p, m, a) -> {
                    if ("reserveStock".equals(m.getName())) {
                        FoodItem f = foodDb.get(a[0]);
                        int qty = (Integer) a[1];
                        if (f != null && f.getAvailableStock() >= qty) {
                            f.setAvailableStock(f.getAvailableStock() - qty);
                            return 1;
                        }
                        return 0;
                    }
                    return null;
                }
        );
    }

    private ObjectProvider<JavaMailSender> createNoOpMailProvider() {
        return new ObjectProvider<>() {
            @Override public JavaMailSender getObject(Object... args) { return null; }
            @Override public JavaMailSender getIfAvailable() { return null; }
            @Override public JavaMailSender getIfUnique() { return null; }
            @Override public JavaMailSender getObject() { return null; }
        };
    }
}

