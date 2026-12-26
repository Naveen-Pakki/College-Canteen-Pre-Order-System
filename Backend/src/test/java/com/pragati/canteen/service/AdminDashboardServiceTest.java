package com.pragati.canteen.service;

import com.pragati.canteen.dto.AdminDashboardSummaryDto;
import com.pragati.canteen.dto.StockAlertsDto;
import com.pragati.canteen.entity.*;
import com.pragati.canteen.enums.MealType;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import com.pragati.canteen.enums.Role;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Module 7 - AdminDashboardService Unit and Revenue Calculation Tests")
class AdminDashboardServiceTest {

    private AdminDashboardService dashboardService;

    private final List<Order> orderDb = new ArrayList<>();
    private final List<Payment> paymentDb = new ArrayList<>();
    private final List<User> userDb = new ArrayList<>();
    private final List<FoodItem> foodDb = new ArrayList<>();
    private final List<StockAuditLog> stockAuditDb = new ArrayList<>();

    @BeforeEach
    void setUp() {
        orderDb.clear();
        paymentDb.clear();
        userDb.clear();
        foodDb.clear();
        stockAuditDb.clear();

        OrderRepository orderRepo = createOrderRepositoryProxy();
        PaymentRepository paymentRepo = createPaymentRepositoryProxy();
        UserRepository userRepo = createUserRepositoryProxy();
        FoodItemRepository foodRepo = createFoodItemRepositoryProxy();
        StockAuditLogRepository auditRepo = createStockAuditRepositoryProxy();

        FoodItemService foodItemService = new FoodItemService(
                foodRepo,
                createCategoryRepositoryProxy(),
                createDailyMenuRepositoryProxy(),
                new CanteenBusinessRuleService(),
                auditRepo
        );

        dashboardService = new AdminDashboardService(
                orderRepo,
                paymentRepo,
                userRepo,
                foodRepo,
                auditRepo,
                foodItemService
        );
    }

    @Test
    @DisplayName("Calculates accurate order counts, user counts, inventory counts, and deduplicated captured revenue")
    void testGetDashboardSummary_AccurateCalculationsAndExclusions() {
        LocalDateTime now = ZonedDateTime.now(CanteenBusinessRuleService.CANTEEN_TIMEZONE).toLocalDateTime();
        LocalDateTime yesterday = now.minusDays(2);

        User s1 = User.builder().id(1L).role(Role.STUDENT).active(true).build();
        User s2 = User.builder().id(2L).role(Role.STUDENT).active(false).build();
        User f1 = User.builder().id(3L).role(Role.FACULTY).active(true).build();
        User a1 = User.builder().id(4L).role(Role.ADMIN).active(true).build();
        userDb.addAll(List.of(s1, s2, f1, a1));

        // Orders today & yesterday across statuses
        Order paidOrder1 = Order.builder().id(1L).orderDate(now).orderStatus(OrderStatus.CONFIRMED)
                .paymentStatus(PaymentStatus.SUCCESS).totalAmount(new BigDecimal("150.00")).build();
        Order paidOrder2 = Order.builder().id(2L).orderDate(now).orderStatus(OrderStatus.PREPARING)
                .paymentStatus(PaymentStatus.SUCCESS).totalAmount(new BigDecimal("200.50")).build();
        Order pendingOrder = Order.builder().id(3L).orderDate(now).orderStatus(OrderStatus.PENDING_PAYMENT)
                .paymentStatus(PaymentStatus.PENDING).totalAmount(new BigDecimal("500.00")).build();
        Order failedOrder = Order.builder().id(4L).orderDate(now).orderStatus(OrderStatus.PAYMENT_FAILED)
                .paymentStatus(PaymentStatus.FAILED).totalAmount(new BigDecimal("300.00")).build();
        Order cancelledOrder = Order.builder().id(5L).orderDate(now).orderStatus(OrderStatus.CANCELLED)
                .paymentStatus(PaymentStatus.REFUNDED).totalAmount(new BigDecimal("100.00")).build();
        Order readyYesterday = Order.builder().id(6L).orderDate(yesterday).orderStatus(OrderStatus.READY_FOR_PICKUP)
                .paymentStatus(PaymentStatus.SUCCESS).totalAmount(new BigDecimal("90.00")).build();
        Order completedYesterday = Order.builder().id(7L).orderDate(yesterday).orderStatus(OrderStatus.COMPLETED)
                .paymentStatus(PaymentStatus.SUCCESS).totalAmount(new BigDecimal("110.00")).build();
        orderDb.addAll(List.of(paidOrder1, paidOrder2, pendingOrder, failedOrder, cancelledOrder, readyYesterday, completedYesterday));

        // Payments: include duplicate webhook payment row on paidOrder1, pending, failed, refunded, and yesterday captured
        paymentDb.add(Payment.builder().id(1L).order(paidOrder1).amount(new BigDecimal("150.00"))
                .paymentStatus(PaymentStatus.SUCCESS).capturedAt(now).build());
        // Duplicate payment row for paidOrder1 -> MUST NOT double count!
        paymentDb.add(Payment.builder().id(2L).order(paidOrder1).amount(new BigDecimal("150.00"))
                .paymentStatus(PaymentStatus.SUCCESS).capturedAt(now).build());
        paymentDb.add(Payment.builder().id(3L).order(paidOrder2).amount(new BigDecimal("200.50"))
                .paymentStatus(PaymentStatus.SUCCESS).capturedAt(now).build());
        // Pending and failed -> MUST BE EXCLUDED!
        paymentDb.add(Payment.builder().id(4L).order(pendingOrder).amount(new BigDecimal("500.00"))
                .paymentStatus(PaymentStatus.PENDING).capturedAt(null).build());
        paymentDb.add(Payment.builder().id(5L).order(failedOrder).amount(new BigDecimal("300.00"))
                .paymentStatus(PaymentStatus.FAILED).capturedAt(null).build());
        // Cancelled/Refunded order -> MUST BE EXCLUDED!
        paymentDb.add(Payment.builder().id(6L).order(cancelledOrder).amount(new BigDecimal("100.00"))
                .paymentStatus(PaymentStatus.REFUNDED).capturedAt(now).build());
        // Yesterday captured payment -> excluded from today's revenue, included in totalSuccessfulRevenue
        paymentDb.add(Payment.builder().id(7L).order(completedYesterday).amount(new BigDecimal("110.00"))
                .paymentStatus(PaymentStatus.SUCCESS).capturedAt(yesterday).build());

        // Food items (1 active in-stock, 1 active low-stock, 1 active out-of-stock, 1 inactive)
        FoodCategory cat = FoodCategory.builder().id(1L).categoryName("Breakfast").build();
        foodDb.add(FoodItem.builder().id(1L).foodName("Idli").category(cat).price(new BigDecimal("40")).mealType(MealType.BREAKFAST).availableStock(40).active(true).build());
        foodDb.add(FoodItem.builder().id(2L).foodName("Vada").category(cat).price(new BigDecimal("35")).mealType(MealType.BREAKFAST).availableStock(5).active(true).build());
        foodDb.add(FoodItem.builder().id(3L).foodName("Puri").category(cat).price(new BigDecimal("45")).mealType(MealType.BREAKFAST).availableStock(0).active(true).build());
        foodDb.add(FoodItem.builder().id(4L).foodName("Old Dish").category(cat).price(new BigDecimal("20")).mealType(MealType.ALL_DAY).availableStock(2).active(false).build());

        AdminDashboardSummaryDto summary = dashboardService.getDashboardSummary(10);

        assertThat(summary.getTimezone()).isEqualTo("Asia/Kolkata");
        assertThat(summary.getTotalOrdersToday()).isEqualTo(5L);
        assertThat(summary.getPendingPaymentOrders()).isEqualTo(1L);
        assertThat(summary.getConfirmedOrders()).isEqualTo(1L);
        assertThat(summary.getPreparingOrders()).isEqualTo(1L);
        assertThat(summary.getReadyForPickupOrders()).isEqualTo(1L);
        assertThat(summary.getCompletedOrders()).isEqualTo(1L);
        assertThat(summary.getCancelledOrders()).isEqualTo(1L);
        assertThat(summary.getPaymentFailedOrders()).isEqualTo(1L);

        // Today's revenue: 150.00 + 200.50 = 350.50 (excludes duplicate row, pending, failed, refunded, yesterday)
        assertThat(summary.getTodaysSuccessfulRevenue()).isEqualByComparingTo("350.50");
        assertThat(summary.getTotalSuccessfulRevenue()).isEqualByComparingTo("460.50");

        assertThat(summary.getTotalRegisteredStudents()).isEqualTo(2L);
        assertThat(summary.getActiveStudents()).isEqualTo(1L);
        assertThat(summary.getTotalRegisteredFaculty()).isEqualTo(1L);
        assertThat(summary.getActiveFaculty()).isEqualTo(1L);

        assertThat(summary.getTotalActiveFoodItems()).isEqualTo(3L);
        assertThat(summary.getLowStockFoodItemCount()).isEqualTo(1L);
        assertThat(summary.getOutOfStockFoodItemCount()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Handles empty database datasets safely without nulls or exceptions")
    void testGetDashboardSummary_EmptyDatabase() {
        AdminDashboardSummaryDto summary = dashboardService.getDashboardSummary(null);

        assertThat(summary.getTotalOrdersToday()).isZero();
        assertThat(summary.getTodaysSuccessfulRevenue()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(summary.getTotalRegisteredStudents()).isZero();
        assertThat(summary.getTotalActiveFoodItems()).isZero();
        assertThat(summary.getLowStockThreshold()).isEqualTo(10);
    }

    @Test
    @DisplayName("Retrieves low-stock alerts, out-of-stock lists, and recent stock adjustment audits")
    void testGetStockAlerts_Success() {
        FoodCategory cat = FoodCategory.builder().id(1L).categoryName("Snacks").build();
        FoodItem inStock = FoodItem.builder().id(1L).foodName("Samosa").category(cat).price(new BigDecimal("20")).mealType(MealType.ALL_DAY).availableStock(30).active(true).build();
        FoodItem lowStock = FoodItem.builder().id(2L).foodName("Cutlet").category(cat).price(new BigDecimal("25")).mealType(MealType.ALL_DAY).availableStock(4).active(true).build();
        FoodItem outOfStock = FoodItem.builder().id(3L).foodName("Puff").category(cat).price(new BigDecimal("30")).mealType(MealType.ALL_DAY).availableStock(0).active(true).build();
        foodDb.addAll(List.of(inStock, lowStock, outOfStock));

        stockAuditDb.add(StockAuditLog.builder()
                .id(1L)
                .foodItem(lowStock)
                .foodNameSnapshot("Cutlet")
                .previousStock(10)
                .newStock(4)
                .delta(-6)
                .adjustedBy("ADMIN001")
                .reason("Manual kitchen sync")
                .adjustedAt(LocalDateTime.now())
                .build());

        StockAlertsDto alerts = dashboardService.getStockAlerts(10);
        assertThat(alerts.getTotalActiveItems()).isEqualTo(3L);
        assertThat(alerts.getInStockCount()).isEqualTo(1L);
        assertThat(alerts.getLowStockCount()).isEqualTo(1L);
        assertThat(alerts.getOutOfStockCount()).isEqualTo(1L);
        assertThat(alerts.getLowStockItems().get(0).getFoodName()).isEqualTo("Cutlet");
        assertThat(alerts.getOutOfStockItems().get(0).getFoodName()).isEqualTo("Puff");
        assertThat(alerts.getRecentAdjustments()).hasSize(1);
    }

    @Test
    @DisplayName("Rejects negative low-stock thresholds")
    void testNegativeThresholds_Rejected() {
        assertThatThrownBy(() -> dashboardService.getDashboardSummary(-1))
                .isInstanceOf(InvalidOperationException.class);
        assertThatThrownBy(() -> dashboardService.getStockAlerts(-5))
                .isInstanceOf(InvalidOperationException.class);
    }

    // =========================================================================
    // In-memory Proxy Repositories simulating exact JPA aggregation behavior
    // =========================================================================

    @SuppressWarnings("unchecked")
    private OrderRepository createOrderRepositoryProxy() {
        return (OrderRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{OrderRepository.class},
                (p, m, a) -> {
                    String name = m.getName();
                    if ("countByOrderDateGreaterThanEqualAndOrderDateLessThan".equals(name)) {
                        LocalDateTime start = (LocalDateTime) a[0];
                        LocalDateTime end = (LocalDateTime) a[1];
                        return orderDb.stream()
                                .filter(o -> o.getOrderDate() != null && !o.getOrderDate().isBefore(start) && o.getOrderDate().isBefore(end))
                                .count();
                    }
                    if ("countOrdersGroupedByStatus".equals(name)) {
                        Map<OrderStatus, Long> counts = new EnumMap<>(OrderStatus.class);
                        for (Order o : orderDb) {
                            counts.merge(o.getOrderStatus(), 1L, Long::sum);
                        }
                        List<Object[]> rows = new ArrayList<>();
                        counts.forEach((k, v) -> rows.add(new Object[]{k, v}));
                        return rows;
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
                (p, m, a) -> {
                    String name = m.getName();
                    if ("calculateSuccessfulRevenueBetween".equals(name)) {
                        LocalDateTime start = (LocalDateTime) a[0];
                        LocalDateTime end = (LocalDateTime) a[1];
                        Map<Long, BigDecimal> uniqueByOrder = new LinkedHashMap<>();
                        for (Payment pay : paymentDb) {
                            if (pay.getPaymentStatus() == PaymentStatus.SUCCESS &&
                                pay.getCapturedAt() != null &&
                                !pay.getCapturedAt().isBefore(start) &&
                                pay.getCapturedAt().isBefore(end) &&
                                pay.getOrder() != null &&
                                pay.getOrder().getPaymentStatus() == PaymentStatus.SUCCESS) {
                                uniqueByOrder.putIfAbsent(pay.getOrder().getId(), pay.getAmount());
                            }
                        }
                        return uniqueByOrder.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
                    }
                    if ("calculateTotalSuccessfulRevenue".equals(name)) {
                        Map<Long, BigDecimal> uniqueByOrder = new LinkedHashMap<>();
                        for (Payment pay : paymentDb) {
                            if (pay.getPaymentStatus() == PaymentStatus.SUCCESS &&
                                pay.getCapturedAt() != null &&
                                pay.getOrder() != null &&
                                pay.getOrder().getPaymentStatus() == PaymentStatus.SUCCESS) {
                                uniqueByOrder.putIfAbsent(pay.getOrder().getId(), pay.getAmount());
                            }
                        }
                        return uniqueByOrder.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
                    }
                    return null;
                }
        );
    }

    @SuppressWarnings("unchecked")
    private UserRepository createUserRepositoryProxy() {
        return (UserRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{UserRepository.class},
                (p, m, a) -> {
                    String name = m.getName();
                    if ("countByRole".equals(name)) {
                        Role role = (Role) a[0];
                        return userDb.stream().filter(u -> u.getRole() == role).count();
                    }
                    if ("countByRoleAndActiveTrue".equals(name)) {
                        Role role = (Role) a[0];
                        return userDb.stream().filter(u -> u.getRole() == role && u.isActive()).count();
                    }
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
                    String name = m.getName();
                    if ("countByActiveTrue".equals(name)) {
                        return foodDb.stream().filter(FoodItem::isActive).count();
                    }
                    if ("countByActiveTrueAndAvailableStockBetween".equals(name)) {
                        int min = (Integer) a[0];
                        int max = (Integer) a[1];
                        return foodDb.stream().filter(f -> f.isActive() && f.getAvailableStock() >= min && f.getAvailableStock() <= max).count();
                    }
                    if ("countByActiveTrueAndAvailableStock".equals(name)) {
                        int stock = (Integer) a[0];
                        return foodDb.stream().filter(f -> f.isActive() && f.getAvailableStock() == stock).count();
                    }
                    if ("findByActiveTrueOrderByAvailableStockAscFoodNameAsc".equals(name)) {
                        return foodDb.stream().filter(FoodItem::isActive).toList();
                    }
                    if ("findByActiveTrueAndAvailableStockBetweenOrderByAvailableStockAscFoodNameAsc".equals(name)) {
                        int min = (Integer) a[0];
                        int max = (Integer) a[1];
                        return foodDb.stream().filter(f -> f.isActive() && f.getAvailableStock() >= min && f.getAvailableStock() <= max).toList();
                    }
                    if ("findByActiveTrueAndAvailableStockOrderByFoodNameAsc".equals(name)) {
                        int stock = (Integer) a[0];
                        return foodDb.stream().filter(f -> f.isActive() && f.getAvailableStock() == stock).toList();
                    }
                    return null;
                }
        );
    }

    @SuppressWarnings("unchecked")
    private StockAuditLogRepository createStockAuditRepositoryProxy() {
        return (StockAuditLogRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{StockAuditLogRepository.class},
                (p, m, a) -> {
                    if ("findTop20ByOrderByAdjustedAtDescIdDesc".equals(m.getName())) {
                        return new ArrayList<>(stockAuditDb);
                    }
                    return null;
                }
        );
    }

    @SuppressWarnings("unchecked")
    private FoodCategoryRepository createCategoryRepositoryProxy() {
        return (FoodCategoryRepository) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{FoodCategoryRepository.class}, (p, m, a) -> null);
    }

    @SuppressWarnings("unchecked")
    private DailyMenuItemRepository createDailyMenuRepositoryProxy() {
        return (DailyMenuItemRepository) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[]{DailyMenuItemRepository.class}, (p, m, a) -> null);
    }
}
