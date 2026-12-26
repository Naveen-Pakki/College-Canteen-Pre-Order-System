package com.pragati.canteen.service;

import com.pragati.canteen.dto.*;
import com.pragati.canteen.entity.*;
import com.pragati.canteen.enums.*;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.repository.*;
import com.pragati.canteen.util.CsvExportUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Module 8 - ReportService & CSV Export Unit Tests")
class ReportServiceTest {

    private ReportService reportService;

    private final List<Order> orderDb = new ArrayList<>();
    private final List<OrderItem> orderItemDb = new ArrayList<>();
    private final List<Payment> paymentDb = new ArrayList<>();
    private final List<FoodItem> foodDb = new ArrayList<>();
    private final List<StockAuditLog> auditDb = new ArrayList<>();

    @BeforeEach
    void setUp() {
        orderDb.clear();
        orderItemDb.clear();
        paymentDb.clear();
        foodDb.clear();
        auditDb.clear();

        FoodItemService foodItemService = new FoodItemService(
                createFoodItemRepositoryProxy(),
                createCategoryRepositoryProxy(),
                createDailyMenuRepositoryProxy(),
                new CanteenBusinessRuleService(),
                createStockAuditRepositoryProxy()
        );

        reportService = new ReportService(
                createPaymentRepositoryProxy(),
                createOrderRepositoryProxy(),
                createOrderItemRepositoryProxy(),
                createFoodItemRepositoryProxy(),
                createStockAuditRepositoryProxy(),
                foodItemService
        );
    }

    private void seedAnalyticsDataset() {
        User student = User.builder().id(1L).registrationId("23A91A0501").role(Role.STUDENT).build();
        FoodCategory breakfast = FoodCategory.builder().id(1L).categoryName("Breakfast").build();
        FoodCategory snacks = FoodCategory.builder().id(2L).categoryName("Snacks").build();

        // Current food prices changed AFTER orders (to verify snapshot isolation)
        FoodItem dosa = FoodItem.builder().id(1L).foodName("Masala Dosa").category(breakfast)
                .price(new BigDecimal("99.00")).mealType(MealType.BREAKFAST).availableStock(25).active(true).availableToday(true).build();
        FoodItem samosa = FoodItem.builder().id(2L).foodName("Samosa, Spicy").category(snacks)
                .price(new BigDecimal("99.00")).mealType(MealType.ALL_DAY).availableStock(4).active(true).availableToday(true).build();
        FoodItem puff = FoodItem.builder().id(3L).foodName("Veg Puff").category(snacks)
                .price(new BigDecimal("30.00")).mealType(MealType.ALL_DAY).availableStock(0).active(true).availableToday(true).build();
        foodDb.addAll(List.of(dosa, samosa, puff));

        LocalDateTime dayNov28 = LocalDateTime.of(2026, 11, 28, 10, 0);
        LocalDateTime dayDec01 = LocalDateTime.of(2026, 12, 1, 9, 30);
        LocalDateTime dayDec09 = LocalDateTime.of(2026, 12, 9, 11, 15);
        LocalDateTime prevPeriodDay = LocalDateTime.of(2026, 11, 10, 10, 0);

        // Previous period order (Nov 10) for comparison
        Order prevOrd = Order.builder().id(10L).orderNumber("PU-2026-000010").tokenNumber("TKT-01").user(student)
                .orderDate(prevPeriodDay).subtotal(new BigDecimal("100.00")).tax(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("100.00")).orderStatus(OrderStatus.COMPLETED)
                .paymentStatus(PaymentStatus.SUCCESS).build();

        // Order 1 (Nov 28): PAID & COMPLETED, old snapshot price 50.00 * 2 = 100.00
        Order o1 = Order.builder().id(1L).orderNumber("PU-2026-000001").tokenNumber("TKT-02").user(student)
                .orderDate(dayNov28).subtotal(new BigDecimal("100.00")).tax(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("100.00")).orderStatus(OrderStatus.COMPLETED)
                .paymentStatus(PaymentStatus.SUCCESS).build();
        OrderItem oi1 = OrderItem.builder().id(1L).order(o1).foodItem(dosa)
                .foodNameSnapshot("Masala Dosa").categoryNameSnapshot("Breakfast")
                .unitPriceSnapshot(new BigDecimal("50.00")).quantity(2).itemSubtotal(new BigDecimal("100.00")).build();

        // Order 2 (Dec 01): PAID & PREPARING, snapshot price 20.00 * 5 = 100.00; plus Dosa 1 * 50.00 = 50.00
        Order o2 = Order.builder().id(2L).orderNumber("PU-2026-000002").tokenNumber("TKT-03").user(student)
                .orderDate(dayDec01).subtotal(new BigDecimal("150.00")).tax(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("150.00")).orderStatus(OrderStatus.PREPARING)
                .paymentStatus(PaymentStatus.SUCCESS).build();
        OrderItem oi2a = OrderItem.builder().id(2L).order(o2).foodItem(samosa)
                .foodNameSnapshot("Samosa, Spicy").categoryNameSnapshot("Snacks")
                .unitPriceSnapshot(new BigDecimal("20.00")).quantity(5).itemSubtotal(new BigDecimal("100.00")).build();
        OrderItem oi2b = OrderItem.builder().id(3L).order(o2).foodItem(dosa)
                .foodNameSnapshot("Masala Dosa").categoryNameSnapshot("Breakfast")
                .unitPriceSnapshot(new BigDecimal("50.00")).quantity(1).itemSubtotal(new BigDecimal("50.00")).build();

        // Order 3 (Dec 09): CANCELLED & REFUNDED (excluded from successful revenue and popular foods!)
        Order o3 = Order.builder().id(3L).orderNumber("PU-2026-000003").tokenNumber("TKT-04").user(student)
                .orderDate(dayDec09).subtotal(new BigDecimal("300.00")).tax(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("300.00")).orderStatus(OrderStatus.CANCELLED)
                .paymentStatus(PaymentStatus.REFUNDED).build();
        OrderItem oi3 = OrderItem.builder().id(4L).order(o3).foodItem(puff)
                .foodNameSnapshot("Veg Puff").categoryNameSnapshot("Snacks")
                .unitPriceSnapshot(new BigDecimal("30.00")).quantity(10).itemSubtotal(new BigDecimal("300.00")).build();

        // Order 4 (Dec 09): PAYMENT_FAILED (excluded from revenue!)
        Order o4 = Order.builder().id(4L).orderNumber("PU-2026-000004").tokenNumber("TKT-05").user(student)
                .orderDate(dayDec09).subtotal(new BigDecimal("80.00")).tax(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("80.00")).orderStatus(OrderStatus.PAYMENT_FAILED)
                .paymentStatus(PaymentStatus.FAILED).build();

        // Order 5 (Dec 09): PENDING_PAYMENT (excluded from revenue!)
        Order o5 = Order.builder().id(5L).orderNumber("PU-2026-000005").tokenNumber("TKT-06").user(student)
                .orderDate(dayDec09).subtotal(new BigDecimal("60.00")).tax(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("60.00")).orderStatus(OrderStatus.PENDING_PAYMENT)
                .paymentStatus(PaymentStatus.PENDING).build();

        orderDb.addAll(List.of(prevOrd, o1, o2, o3, o4, o5));
        orderItemDb.addAll(List.of(oi1, oi2a, oi2b, oi3));

        // Payments (including duplicate webhook capture row on o1!)
        paymentDb.add(Payment.builder().id(10L).order(prevOrd).amount(new BigDecimal("100.00"))
                .paymentStatus(PaymentStatus.SUCCESS).capturedAt(prevPeriodDay).createdAt(prevPeriodDay).build());
        paymentDb.add(Payment.builder().id(1L).order(o1).amount(new BigDecimal("100.00"))
                .paymentStatus(PaymentStatus.SUCCESS).capturedAt(dayNov28).createdAt(dayNov28).build());
        // Duplicate payment row on o1 -> must be deduplicated!
        paymentDb.add(Payment.builder().id(2L).order(o1).amount(new BigDecimal("100.00"))
                .paymentStatus(PaymentStatus.SUCCESS).capturedAt(dayNov28).createdAt(dayNov28).build());
        paymentDb.add(Payment.builder().id(3L).order(o2).amount(new BigDecimal("150.00"))
                .paymentStatus(PaymentStatus.SUCCESS).capturedAt(dayDec01).createdAt(dayDec01).build());
        // Refunded, failed, pending -> all excluded from revenue!
        paymentDb.add(Payment.builder().id(4L).order(o3).amount(new BigDecimal("300.00"))
                .paymentStatus(PaymentStatus.REFUNDED).capturedAt(dayDec09).createdAt(dayDec09).build());
        paymentDb.add(Payment.builder().id(5L).order(o4).amount(new BigDecimal("80.00"))
                .paymentStatus(PaymentStatus.FAILED).capturedAt(null).createdAt(dayDec09).build());
        paymentDb.add(Payment.builder().id(6L).order(o5).amount(new BigDecimal("60.00"))
                .paymentStatus(PaymentStatus.PENDING).capturedAt(null).createdAt(dayDec09).build());

        auditDb.add(StockAuditLog.builder().id(1L).foodItem(samosa).foodNameSnapshot("Samosa, Spicy")
                .previousStock(10).newStock(4).delta(-6).adjustedBy("ADMIN001").reason("Damaged batch")
                .adjustedAt(dayDec09).build());
    }

    @Test
    @DisplayName("Sales report excludes duplicates/pending/failed/refunded and computes period comparison accurately")
    void testSalesReport_DailyGroupingAndExclusions() {
        seedAnalyticsDataset();

        LocalDate start = LocalDate.of(2026, 11, 25);
        LocalDate end = LocalDate.of(2026, 12, 10);

        SalesReportDto report = reportService.getSalesReport(start, end, "DAILY", null);

        // Total revenue: o1 (100.00) + o2 (150.00) = 250.00 (excludes prevOrd, duplicate row, o3 refunded, o4 failed, o5 pending)
        assertThat(report.getTotalSuccessfulRevenue()).isEqualByComparingTo("250.00");
        assertThat(report.getTotalCapturedPayments()).isEqualTo(2L);
        assertThat(report.getTotalOrders()).isEqualTo(5L);
        assertThat(report.getAverageOrderValue()).isEqualByComparingTo("125.00");

        // Daily series has entries for Nov 28, Dec 01, Dec 09
        assertThat(report.getGroupedRevenue()).hasSize(3);
        assertThat(report.getGroupedRevenue().get(0).getRevenue()).isEqualByComparingTo("100.00");
        assertThat(report.getGroupedRevenue().get(1).getRevenue()).isEqualByComparingTo("150.00");
        assertThat(report.getGroupedRevenue().get(2).getRevenue()).isEqualByComparingTo("0.00");

        // Previous equivalent period (Nov 9 .. Nov 24) had prevOrd = 100.00 -> +150.00 (+150.00%)
        assertThat(report.getPreviousPeriodComparison().getPreviousSuccessfulRevenue()).isEqualByComparingTo("100.00");
        assertThat(report.getPreviousPeriodComparison().getRevenueChangeAmount()).isEqualByComparingTo("150.00");
        assertThat(report.getPreviousPeriodComparison().getRevenueChangePercentage()).isEqualByComparingTo("150.00");
        assertThat(report.getPreviousPeriodComparison().isPercentageComparable()).isTrue();
    }

    @Test
    @DisplayName("Sales report groups accurately by WEEKLY and MONTHLY")
    void testSalesReport_WeeklyAndMonthlyGrouping() {
        seedAnalyticsDataset();

        LocalDate start = LocalDate.of(2026, 11, 25);
        LocalDate end = LocalDate.of(2026, 12, 10);

        SalesReportDto weekly = reportService.getSalesReport(start, end, "WEEKLY", null);
        // Nov 28 = W48, Dec 01 = W49, Dec 09 = W50
        assertThat(weekly.getGroupedRevenue()).hasSize(3);
        assertThat(weekly.getGroupedRevenue().get(0).getPeriodLabel()).isEqualTo("2026-W48");
        assertThat(weekly.getGroupedRevenue().get(1).getPeriodLabel()).isEqualTo("2026-W49");

        SalesReportDto monthly = reportService.getSalesReport(start, end, "MONTHLY", null);
        assertThat(monthly.getGroupedRevenue()).hasSize(2);
        assertThat(monthly.getGroupedRevenue().get(0).getPeriodLabel()).isEqualTo("2026-11");
        assertThat(monthly.getGroupedRevenue().get(0).getRevenue()).isEqualByComparingTo("100.00");
        assertThat(monthly.getGroupedRevenue().get(1).getPeriodLabel()).isEqualTo("2026-12");
        assertThat(monthly.getGroupedRevenue().get(1).getRevenue()).isEqualByComparingTo("150.00");
    }

    @Test
    @DisplayName("Order report keeps OrderStatus and PaymentStatus independent and computes daily counts")
    void testOrderReport_StatusBreakdowns() {
        seedAnalyticsDataset();

        OrderReportDto report = reportService.getOrderReport(
                LocalDate.of(2026, 11, 25), LocalDate.of(2026, 12, 10),
                null, null, 0, 10, "orderDate", "desc"
        );

        assertThat(report.getTotalOrders()).isEqualTo(5L);
        assertThat(report.getCompletedOrders()).isEqualTo(1L);
        assertThat(report.getCancelledOrders()).isEqualTo(1L);
        assertThat(report.getPaymentFailedCount()).isEqualTo(1L);
        assertThat(report.getOrdersByOrderStatus().get(OrderStatus.PREPARING)).isEqualTo(1L);
        assertThat(report.getOrdersByPaymentStatus().get(PaymentStatus.SUCCESS)).isEqualTo(2L);
        assertThat(report.getOrdersByPaymentStatus().get(PaymentStatus.REFUNDED)).isEqualTo(1L);
        assertThat(report.getAverageOrderValue()).isEqualByComparingTo("125.00");
        assertThat(report.getDailyOrderCounts()).hasSize(3);
    }

    @Test
    @DisplayName("Popular foods and category performance use order-time snapshots and exclude cancelled/refunded items")
    void testPopularFoodsAndCategoryPerformance() {
        seedAnalyticsDataset();

        LocalDate start = LocalDate.of(2026, 11, 25);
        LocalDate end = LocalDate.of(2026, 12, 10);

        // By quantity: Samosa (qty 5, sales 100.00) beats Masala Dosa (qty 3, sales 150.00); Veg Puff (cancelled) excluded!
        PopularFoodReportDto byQty = reportService.getPopularFoodsReport(start, end, "quantity", 10);
        assertThat(byQty.getItems()).hasSize(2);
        assertThat(byQty.getItems().get(0).getFoodName()).isEqualTo("Samosa, Spicy");
        assertThat(byQty.getItems().get(0).getTotalQuantitySold()).isEqualTo(5L);
        assertThat(byQty.getItems().get(0).getTotalSalesAmount()).isEqualByComparingTo("100.00");

        // By revenue: Masala Dosa (150.00 snapshot revenue, NOT 99*3 current price!) beats Samosa (100.00)
        PopularFoodReportDto byRev = reportService.getPopularFoodsReport(start, end, "revenue", 10);
        assertThat(byRev.getItems().get(0).getFoodName()).isEqualTo("Masala Dosa");
        assertThat(byRev.getItems().get(0).getTotalSalesAmount()).isEqualByComparingTo("150.00");
        assertThat(byRev.getItems().get(0).getOrderCount()).isEqualTo(2L);

        // Category Performance: Breakfast = 150/250 = 60.00%, Snacks = 100/250 = 40.00%
        CategoryPerformanceReportDto catPerf = reportService.getCategoryPerformanceReport(start, end);
        assertThat(catPerf.getTotalSalesAmount()).isEqualByComparingTo("250.00");
        assertThat(catPerf.getCategories()).hasSize(2);
        assertThat(catPerf.getCategories().get(0).getCategoryName()).isEqualTo("Breakfast");
        assertThat(catPerf.getCategories().get(0).getPercentageContribution()).isEqualByComparingTo("60.00");
        assertThat(catPerf.getCategories().get(1).getCategoryName()).isEqualTo("Snacks");
        assertThat(catPerf.getCategories().get(1).getPercentageContribution()).isEqualByComparingTo("40.00");
    }

    @Test
    @DisplayName("Inventory report returns accurate stock counts and stock adjustment audits")
    void testInventoryReport() {
        seedAnalyticsDataset();

        InventoryReportDto inv = reportService.getInventoryReport(10);
        assertThat(inv.getTotalActiveItems()).isEqualTo(3L);
        assertThat(inv.getInStockCount()).isEqualTo(1L);
        assertThat(inv.getLowStockCount()).isEqualTo(1L);
        assertThat(inv.getOutOfStockCount()).isEqualTo(1L);
        assertThat(inv.getTotalStockUnitsAvailable()).isEqualTo(29L);
        assertThat(inv.getRecentStockAdjustments()).hasSize(1);
    }

    @Test
    @DisplayName("Validates date ranges, grouping parameters, and handles empty datasets cleanly")
    void testValidationAndEmptyDatasets() {
        assertThatThrownBy(() -> reportService.getSalesReport(
                LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1), "DAILY", null))
                .isInstanceOf(InvalidOperationException.class);

        assertThatThrownBy(() -> reportService.getSalesReport(null, null, "HOURLY", null))
                .isInstanceOf(InvalidOperationException.class);

        assertThatThrownBy(() -> reportService.getPopularFoodsReport(null, null, "invalidSort", 10))
                .isInstanceOf(InvalidOperationException.class);

        // Empty dataset check across all reports & CSV exports
        SalesReportDto emptySales = reportService.getSalesReport(null, null, "DAILY", null);
        assertThat(emptySales.getTotalSuccessfulRevenue()).isEqualByComparingTo("0.00");
        assertThat(emptySales.getGroupedRevenue()).isEmpty();

        String emptyCsv = reportService.exportSalesReportCsv(null, null, "DAILY", null);
        assertThat(emptyCsv).startsWith("Period,Period Start,Period End");
    }

    @Test
    @DisplayName("CSV escaping quotes commas, quotes, newlines, and neutralizes formula injection")
    void testCsvEscapingAndExports() {
        seedAnalyticsDataset();

        assertThat(CsvExportUtil.escape("Samosa, Spicy")).isEqualTo("\"Samosa, Spicy\"");
        assertThat(CsvExportUtil.escape("Chef \"Special\"")).isEqualTo("\"Chef \"\"Special\"\"\"");
        assertThat(CsvExportUtil.escape("=SUM(A1:A2)")).isEqualTo("'=SUM(A1:A2)");

        String popularCsv = reportService.exportPopularFoodsCsv(
                LocalDate.of(2026, 11, 25), LocalDate.of(2026, 12, 10), "quantity", 10);
        assertThat(popularCsv).contains("\"Samosa, Spicy\"");
        assertThat(popularCsv).contains("100.00");

        String ordersCsv = reportService.exportOrderReportCsv(
                LocalDate.of(2026, 11, 25), LocalDate.of(2026, 12, 10), null, null);
        assertThat(ordersCsv).contains("PU-2026-000001");
        assertThat(ordersCsv).doesNotContain("password");

        String invCsv = reportService.exportInventoryReportCsv(10);
        assertThat(invCsv).contains("LOW_STOCK").contains("OUT_OF_STOCK").contains("IN_STOCK");
    }

    // =========================================================================
    // Proxy Repositories simulating exact JPQL aggregation
    // =========================================================================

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
                        return getDeduplicatedCapturedPayments(start, end).stream()
                                .map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
                    }
                    if ("countDistinctCapturedOrdersBetween".equals(name)) {
                        return (long) getDeduplicatedCapturedPayments((LocalDateTime) a[0], (LocalDateTime) a[1]).size();
                    }
                    if ("aggregateDailyCapturedRevenueBetween".equals(name)) {
                        Map<LocalDate, List<Payment>> byDate = new TreeMap<>();
                        for (Payment pay : getDeduplicatedCapturedPayments((LocalDateTime) a[0], (LocalDateTime) a[1])) {
                            byDate.computeIfAbsent(pay.getCapturedAt().toLocalDate(), d -> new ArrayList<>()).add(pay);
                        }
                        List<Object[]> rows = new ArrayList<>();
                        byDate.forEach((d, list) -> {
                            BigDecimal sum = list.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
                            rows.add(new Object[]{d, sum, (long) list.size()});
                        });
                        return rows;
                    }
                    if ("aggregatePaymentAttemptsByStatusBetween".equals(name)) {
                        PaymentStatus ps = (PaymentStatus) a[0];
                        LocalDateTime start = (LocalDateTime) a[1];
                        LocalDateTime end = (LocalDateTime) a[2];
                        List<Payment> matched = paymentDb.stream()
                                .filter(pay -> pay.getPaymentStatus() == ps && !pay.getCreatedAt().isBefore(start) && pay.getCreatedAt().isBefore(end))
                                .toList();
                        BigDecimal sum = matched.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
                        return List.<Object[]>of(new Object[]{(long) matched.size(), sum});
                    }
                    return null;
                }
        );
    }

    private List<Payment> getDeduplicatedCapturedPayments(LocalDateTime start, LocalDateTime end) {
        Map<Long, Payment> map = new LinkedHashMap<>();
        for (Payment pay : paymentDb) {
            if (pay.getPaymentStatus() == PaymentStatus.SUCCESS &&
                pay.getCapturedAt() != null &&
                !pay.getCapturedAt().isBefore(start) &&
                pay.getCapturedAt().isBefore(end) &&
                pay.getOrder() != null &&
                pay.getOrder().getPaymentStatus() == PaymentStatus.SUCCESS &&
                pay.getOrder().getOrderStatus() != OrderStatus.CANCELLED &&
                pay.getOrder().getOrderStatus() != OrderStatus.PAYMENT_FAILED &&
                pay.getOrder().getOrderStatus() != OrderStatus.EXPIRED) {
                map.putIfAbsent(pay.getOrder().getId(), pay);
            }
        }
        return new ArrayList<>(map.values());
    }

    @SuppressWarnings("unchecked")
    private OrderRepository createOrderRepositoryProxy() {
        return (OrderRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{OrderRepository.class},
                (p, m, a) -> {
                    String name = m.getName();
                    if ("countByOrderDateGreaterThanEqualAndOrderDateLessThan".equals(name)) {
                        LocalDateTime s = (LocalDateTime) a[0];
                        LocalDateTime e = (LocalDateTime) a[1];
                        return orderDb.stream().filter(o -> !o.getOrderDate().isBefore(s) && o.getOrderDate().isBefore(e)).count();
                    }
                    if ("countOrdersGroupedByStatusBetween".equals(name)) {
                        LocalDateTime s = (LocalDateTime) a[0];
                        LocalDateTime e = (LocalDateTime) a[1];
                        Map<OrderStatus, Long> map = new EnumMap<>(OrderStatus.class);
                        orderDb.stream().filter(o -> !o.getOrderDate().isBefore(s) && o.getOrderDate().isBefore(e))
                                .forEach(o -> map.merge(o.getOrderStatus(), 1L, Long::sum));
                        List<Object[]> rows = new ArrayList<>();
                        map.forEach((k, v) -> rows.add(new Object[]{k, v}));
                        return rows;
                    }
                    if ("countOrdersGroupedByPaymentStatusBetween".equals(name)) {
                        LocalDateTime s = (LocalDateTime) a[0];
                        LocalDateTime e = (LocalDateTime) a[1];
                        Map<PaymentStatus, Long> map = new EnumMap<>(PaymentStatus.class);
                        orderDb.stream().filter(o -> !o.getOrderDate().isBefore(s) && o.getOrderDate().isBefore(e))
                                .forEach(o -> map.merge(o.getPaymentStatus(), 1L, Long::sum));
                        List<Object[]> rows = new ArrayList<>();
                        map.forEach((k, v) -> rows.add(new Object[]{k, v}));
                        return rows;
                    }
                    if ("aggregateDailyOrderCountsBetween".equals(name)) {
                        LocalDateTime s = (LocalDateTime) a[0];
                        LocalDateTime e = (LocalDateTime) a[1];
                        Map<LocalDate, List<Order>> byDate = new TreeMap<>();
                        orderDb.stream().filter(o -> !o.getOrderDate().isBefore(s) && o.getOrderDate().isBefore(e))
                                .forEach(o -> byDate.computeIfAbsent(o.getOrderDate().toLocalDate(), d -> new ArrayList<>()).add(o));
                        List<Object[]> rows = new ArrayList<>();
                        byDate.forEach((d, list) -> rows.add(new Object[]{
                                d,
                                (long) list.size(),
                                list.stream().filter(o -> o.getOrderStatus() == OrderStatus.COMPLETED).count(),
                                list.stream().filter(o -> o.getOrderStatus() == OrderStatus.CANCELLED).count()
                        }));
                        return rows;
                    }
                    if ("calculateAveragePaidOrderValueBetween".equals(name)) {
                        LocalDateTime s = (LocalDateTime) a[0];
                        LocalDateTime e = (LocalDateTime) a[1];
                        var paid = orderDb.stream()
                                .filter(o -> !o.getOrderDate().isBefore(s) && o.getOrderDate().isBefore(e))
                                .filter(o -> o.getPaymentStatus() == PaymentStatus.SUCCESS && o.getOrderStatus() != OrderStatus.CANCELLED)
                                .toList();
                        if (paid.isEmpty()) return null;
                        BigDecimal sum = paid.stream().map(Order::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
                        return sum.doubleValue() / paid.size();
                    }
                    if ("filterOrdersAdmin".equals(name)) {
                        LocalDateTime s = (LocalDateTime) a[2];
                        LocalDateTime e = (LocalDateTime) a[3];
                        Pageable pageable = (Pageable) a[7];
                        List<Order> list = orderDb.stream()
                                .filter(o -> !o.getOrderDate().isBefore(s) && o.getOrderDate().isBefore(e))
                                .toList();
                        return new PageImpl<>(list, pageable, list.size());
                    }
                    return null;
                }
        );
    }

    @SuppressWarnings("unchecked")
    private OrderItemRepository createOrderItemRepositoryProxy() {
        return (OrderItemRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{OrderItemRepository.class},
                (p, m, a) -> {
                    String name = m.getName();
                    LocalDateTime s = (LocalDateTime) a[0];
                    LocalDateTime e = (LocalDateTime) a[1];

                    List<OrderItem> validItems = orderItemDb.stream()
                            .filter(oi -> oi.getOrder() != null &&
                                    !oi.getOrder().getOrderDate().isBefore(s) &&
                                    oi.getOrder().getOrderDate().isBefore(e) &&
                                    oi.getOrder().getPaymentStatus() == PaymentStatus.SUCCESS &&
                                    oi.getOrder().getOrderStatus() != OrderStatus.CANCELLED &&
                                    oi.getOrder().getOrderStatus() != OrderStatus.PAYMENT_FAILED &&
                                    oi.getOrder().getOrderStatus() != OrderStatus.EXPIRED &&
                                    oi.getOrder().getOrderStatus() != OrderStatus.PENDING_PAYMENT)
                            .toList();

                    if ("aggregatePopularFoodsByQuantity".equals(name) || "aggregatePopularFoodsByRevenue".equals(name)) {
                        Map<String, List<OrderItem>> grouped = new LinkedHashMap<>();
                        validItems.forEach(oi -> grouped.computeIfAbsent(oi.getFoodNameSnapshot(), k -> new ArrayList<>()).add(oi));
                        List<Object[]> rows = new ArrayList<>();
                        grouped.forEach((foodName, list) -> {
                            long qty = list.stream().mapToLong(OrderItem::getQuantity).sum();
                            BigDecimal sum = list.stream().map(OrderItem::getItemSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
                            long ordCount = list.stream().map(oi -> oi.getOrder().getId()).distinct().count();
                            rows.add(new Object[]{foodName, list.get(0).getCategoryNameSnapshot(), qty, sum, ordCount});
                        });
                        if ("aggregatePopularFoodsByQuantity".equals(name)) {
                            rows.sort((r1, r2) -> Long.compare((Long) r2[2], (Long) r1[2]));
                        } else {
                            rows.sort((r1, r2) -> ((BigDecimal) r2[3]).compareTo((BigDecimal) r1[3]));
                        }
                        return rows;
                    }
                    if ("aggregateCategoryPerformance".equals(name)) {
                        Map<String, List<OrderItem>> grouped = new LinkedHashMap<>();
                        validItems.forEach(oi -> grouped.computeIfAbsent(oi.getCategoryNameSnapshot(), k -> new ArrayList<>()).add(oi));
                        List<Object[]> rows = new ArrayList<>();
                        grouped.forEach((cat, list) -> {
                            long qty = list.stream().mapToLong(OrderItem::getQuantity).sum();
                            BigDecimal sum = list.stream().map(OrderItem::getItemSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
                            long ordCount = list.stream().map(oi -> oi.getOrder().getId()).distinct().count();
                            rows.add(new Object[]{cat, qty, sum, ordCount});
                        });
                        rows.sort((r1, r2) -> ((BigDecimal) r2[2]).compareTo((BigDecimal) r1[2]));
                        return rows;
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
                    if ("findByActiveTrueOrderByAvailableStockAscFoodNameAsc".equals(m.getName())) {
                        return foodDb.stream().filter(FoodItem::isActive).toList();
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
                    if ("findTop20ByOrderByAdjustedAtDescIdDesc".equals(m.getName())) return new ArrayList<>(auditDb);
                    if ("count".equals(m.getName())) return (long) auditDb.size();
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
