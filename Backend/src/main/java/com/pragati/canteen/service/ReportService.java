package com.pragati.canteen.service;

import com.pragati.canteen.dto.*;
import com.pragati.canteen.entity.FoodItem;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import com.pragati.canteen.enums.ReportGrouping;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.repository.*;
import com.pragati.canteen.util.CsvExportUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.time.temporal.WeekFields;
import java.util.*;

/**
 * Analytics and Reporting Service for the Pragati University Canteen Admin Portal.
 * Uses database-level aggregation, Asia/Kolkata timezone boundaries, immutable
 * order-item snapshots, and strict payment deduplication.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final Set<String> ALLOWED_ORDER_SORT_FIELDS = Set.of(
            "orderDate", "totalAmount", "orderNumber", "orderStatus", "paymentStatus", "createdAt"
    );

    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final FoodItemRepository foodItemRepository;
    private final StockAuditLogRepository stockAuditLogRepository;
    private final FoodItemService foodItemService;

    // =========================================================================
    // 1. Sales & Revenue Report
    // =========================================================================

    @Transactional(readOnly = true)
    public SalesReportDto getSalesReport(
            LocalDate startDateParam,
            LocalDate endDateParam,
            String groupByParam,
            PaymentStatus paymentStatusFilter
    ) {
        DateRange range = resolveAndValidateDateRange(startDateParam, endDateParam);
        ReportGrouping grouping = ReportGrouping.fromValue(groupByParam);

        LocalDateTime startDt = range.startDate().atStartOfDay();
        LocalDateTime endDt = range.endDate().plusDays(1).atStartOfDay();

        // 1. Core KPIs (strictly captured SUCCESS payments on valid non-cancelled/non-refunded orders)
        BigDecimal totalSuccessfulRevenue = safeMoney(paymentRepository.calculateSuccessfulRevenueBetween(startDt, endDt));
        long totalCapturedPayments = paymentRepository.countDistinctCapturedOrdersBetween(startDt, endDt);
        long totalOrders = orderRepository.countByOrderDateGreaterThanEqualAndOrderDateLessThan(startDt, endDt);

        BigDecimal averageOrderValue = totalCapturedPayments > 0
                ? totalSuccessfulRevenue.divide(BigDecimal.valueOf(totalCapturedPayments), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        // 2. Optional filtered payment status breakdown
        PaymentStatus effectiveFilter = paymentStatusFilter != null ? paymentStatusFilter : PaymentStatus.SUCCESS;
        long filteredCount = 0L;
        BigDecimal filteredAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        List<Object[]> filteredRows = paymentRepository.aggregatePaymentAttemptsByStatusBetween(effectiveFilter, startDt, endDt);
        if (filteredRows != null && !filteredRows.isEmpty() && filteredRows.get(0) != null) {
            Object[] row = filteredRows.get(0);
            filteredCount = toLong(row[0]);
            filteredAmount = safeMoney(toBigDecimal(row[1]));
        }

        // 3. Daily aggregated captured revenue & daily order counts merged into grouping buckets
        Map<LocalDate, DailySalesBucket> dailyMap = new TreeMap<>();

        List<Object[]> revenueRows = paymentRepository.aggregateDailyCapturedRevenueBetween(startDt, endDt);
        if (revenueRows != null) {
            for (Object[] row : revenueRows) {
                LocalDate date = toLocalDate(row[0]);
                if (date != null) {
                    DailySalesBucket bucket = dailyMap.computeIfAbsent(date, d -> new DailySalesBucket());
                    bucket.revenue = safeMoney(toBigDecimal(row[1]));
                    bucket.capturedCount = toLong(row[2]);
                }
            }
        }

        List<Object[]> orderRows = orderRepository.aggregateDailyOrderCountsBetween(startDt, endDt);
        if (orderRows != null) {
            for (Object[] row : orderRows) {
                LocalDate date = toLocalDate(row[0]);
                if (date != null) {
                    DailySalesBucket bucket = dailyMap.computeIfAbsent(date, d -> new DailySalesBucket());
                    bucket.orderCount = toLong(row[1]);
                }
            }
        }

        List<SalesReportDto.SalesPeriodDto> groupedSeries = buildGroupedSeries(dailyMap, grouping);

        // 4. Previous equivalent period comparison
        long spanDays = ChronoUnit.DAYS.between(range.startDate(), range.endDate()) + 1;
        LocalDate prevEnd = range.startDate().minusDays(1);
        LocalDate prevStart = prevEnd.minusDays(spanDays - 1);
        LocalDateTime prevStartDt = prevStart.atStartOfDay();
        LocalDateTime prevEndDt = range.startDate().atStartOfDay();

        BigDecimal prevRevenue = safeMoney(paymentRepository.calculateSuccessfulRevenueBetween(prevStartDt, prevEndDt));
        long prevOrders = orderRepository.countByOrderDateGreaterThanEqualAndOrderDateLessThan(prevStartDt, prevEndDt);

        BigDecimal revChange = totalSuccessfulRevenue.subtract(prevRevenue).setScale(2, RoundingMode.HALF_UP);
        boolean comparable = prevRevenue.compareTo(BigDecimal.ZERO) > 0;
        BigDecimal revChangePct = comparable
                ? revChange.multiply(HUNDRED).divide(prevRevenue, 2, RoundingMode.HALF_UP)
                : null;

        SalesReportDto.PeriodComparisonDto comparison = SalesReportDto.PeriodComparisonDto.builder()
                .previousStartDate(prevStart)
                .previousEndDate(prevEnd)
                .previousSuccessfulRevenue(prevRevenue)
                .previousTotalOrders(prevOrders)
                .revenueChangeAmount(revChange)
                .revenueChangePercentage(revChangePct)
                .percentageComparable(comparable)
                .build();

        return SalesReportDto.builder()
                .startDate(range.startDate())
                .endDate(range.endDate())
                .timezone(CanteenBusinessRuleService.CANTEEN_TIMEZONE.getId())
                .groupBy(grouping)
                .paymentStatusFilter(paymentStatusFilter)
                .totalSuccessfulRevenue(totalSuccessfulRevenue)
                .totalCapturedPayments(totalCapturedPayments)
                .totalOrders(totalOrders)
                .paidOrdersCount(totalCapturedPayments)
                .averageOrderValue(averageOrderValue)
                .filteredPaymentRecordsCount(filteredCount)
                .filteredPaymentRecordsAmount(filteredAmount)
                .groupedRevenue(groupedSeries)
                .previousPeriodComparison(comparison)
                .build();
    }

    // =========================================================================
    // 2. Order Reports
    // =========================================================================

    @Transactional(readOnly = true)
    public OrderReportDto getOrderReport(
            LocalDate startDateParam,
            LocalDate endDateParam,
            OrderStatus orderStatusFilter,
            PaymentStatus paymentStatusFilter,
            int page,
            int size,
            String sortBy,
            String direction
    ) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidOperationException("Invalid pagination parameters: page must be >= 0 and size between 1 and 100.");
        }
        if (!ALLOWED_ORDER_SORT_FIELDS.contains(sortBy)) {
            throw new InvalidOperationException("Invalid sortBy field: " + sortBy);
        }

        DateRange range = resolveAndValidateDateRange(startDateParam, endDateParam);
        LocalDateTime startDt = range.startDate().atStartOfDay();
        LocalDateTime endDt = range.endDate().plusDays(1).atStartOfDay();

        // Separate OrderStatus and PaymentStatus aggregations
        Map<OrderStatus, Long> byOrderStatus = new EnumMap<>(OrderStatus.class);
        for (OrderStatus st : OrderStatus.values()) {
            byOrderStatus.put(st, 0L);
        }
        List<Object[]> orderStatusRows = orderRepository.countOrdersGroupedByStatusBetween(startDt, endDt);
        long totalOrders = 0L;
        if (orderStatusRows != null) {
            for (Object[] row : orderStatusRows) {
                if (row != null && row.length >= 2 && row[0] instanceof OrderStatus st) {
                    long count = toLong(row[1]);
                    byOrderStatus.put(st, count);
                    totalOrders += count;
                }
            }
        }

        Map<PaymentStatus, Long> byPaymentStatus = new EnumMap<>(PaymentStatus.class);
        for (PaymentStatus ps : PaymentStatus.values()) {
            byPaymentStatus.put(ps, 0L);
        }
        List<Object[]> paymentStatusRows = orderRepository.countOrdersGroupedByPaymentStatusBetween(startDt, endDt);
        if (paymentStatusRows != null) {
            for (Object[] row : paymentStatusRows) {
                if (row != null && row.length >= 2 && row[0] instanceof PaymentStatus ps) {
                    byPaymentStatus.put(ps, toLong(row[1]));
                }
            }
        }

        List<OrderReportDto.DailyOrderCountDto> dailyCounts = new ArrayList<>();
        List<Object[]> dailyRows = orderRepository.aggregateDailyOrderCountsBetween(startDt, endDt);
        if (dailyRows != null) {
            for (Object[] row : dailyRows) {
                LocalDate date = toLocalDate(row[0]);
                if (date != null) {
                    dailyCounts.add(OrderReportDto.DailyOrderCountDto.builder()
                            .date(date)
                            .orderCount(toLong(row[1]))
                            .completedCount(toLong(row[2]))
                            .cancelledCount(toLong(row[3]))
                            .build());
                }
            }
        }

        Double avgDouble = orderRepository.calculateAveragePaidOrderValueBetween(startDt, endDt);
        BigDecimal avgOrderValue = avgDouble != null
                ? BigDecimal.valueOf(avgDouble).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        Sort sort = "asc".equalsIgnoreCase(direction) ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);
        Page<OrderDto> ordersPage = orderRepository.filterOrdersAdmin(
                orderStatusFilter, paymentStatusFilter, startDt, endDt, null, null, null, pageable
        ).map(OrderDto::fromEntity);

        return OrderReportDto.builder()
                .startDate(range.startDate())
                .endDate(range.endDate())
                .timezone(CanteenBusinessRuleService.CANTEEN_TIMEZONE.getId())
                .totalOrders(totalOrders)
                .completedOrders(byOrderStatus.getOrDefault(OrderStatus.COMPLETED, 0L))
                .cancelledOrders(byOrderStatus.getOrDefault(OrderStatus.CANCELLED, 0L))
                .paymentFailedCount(byPaymentStatus.getOrDefault(PaymentStatus.FAILED, 0L))
                .averageOrderValue(avgOrderValue)
                .ordersByOrderStatus(byOrderStatus)
                .ordersByPaymentStatus(byPaymentStatus)
                .dailyOrderCounts(dailyCounts)
                .orders(ordersPage)
                .build();
    }

    // =========================================================================
    // 3. Popular Food Items Report
    // =========================================================================

    @Transactional(readOnly = true)
    public PopularFoodReportDto getPopularFoodsReport(
            LocalDate startDateParam,
            LocalDate endDateParam,
            String sortByParam,
            int limit
    ) {
        if (limit < 1 || limit > 100) {
            throw new InvalidOperationException("Limit must be between 1 and 100.");
        }
        String sortBy = (sortByParam != null && !sortByParam.trim().isEmpty()) ? sortByParam.trim().toLowerCase() : "quantity";
        if (!"quantity".equals(sortBy) && !"revenue".equals(sortBy)) {
            throw new InvalidOperationException("Invalid sortBy parameter '" + sortByParam + "'. Supported: quantity, revenue.");
        }

        DateRange range = resolveAndValidateDateRange(startDateParam, endDateParam);
        LocalDateTime startDt = range.startDate().atStartOfDay();
        LocalDateTime endDt = range.endDate().plusDays(1).atStartOfDay();

        Pageable topPage = PageRequest.of(0, limit);
        List<Object[]> rows = "revenue".equals(sortBy)
                ? orderItemRepository.aggregatePopularFoodsByRevenue(startDt, endDt, topPage)
                : orderItemRepository.aggregatePopularFoodsByQuantity(startDt, endDt, topPage);

        List<PopularFoodReportDto.PopularFoodItemStat> stats = new ArrayList<>();
        long totalUnits = 0L;
        BigDecimal totalRevenue = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        if (rows != null) {
            int rank = 1;
            for (Object[] row : rows) {
                String foodName = row[0] != null ? row[0].toString() : "Unknown Item";
                String categoryName = row[1] != null ? row[1].toString() : "General";
                long qty = toLong(row[2]);
                BigDecimal sales = safeMoney(toBigDecimal(row[3]));
                long orderCount = toLong(row[4]);
                BigDecimal avgUnitPrice = qty > 0
                        ? sales.divide(BigDecimal.valueOf(qty), 2, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

                totalUnits += qty;
                totalRevenue = totalRevenue.add(sales);

                stats.add(PopularFoodReportDto.PopularFoodItemStat.builder()
                        .rank(rank++)
                        .foodName(foodName)
                        .categoryName(categoryName)
                        .totalQuantitySold(qty)
                        .totalSalesAmount(sales)
                        .orderCount(orderCount)
                        .averageUnitPrice(avgUnitPrice)
                        .build());
            }
        }

        return PopularFoodReportDto.builder()
                .startDate(range.startDate())
                .endDate(range.endDate())
                .timezone(CanteenBusinessRuleService.CANTEEN_TIMEZONE.getId())
                .sortedBy(sortBy)
                .limit(limit)
                .totalUnitsSold(totalUnits)
                .totalSalesRevenue(totalRevenue.setScale(2, RoundingMode.HALF_UP))
                .items(stats)
                .build();
    }

    // =========================================================================
    // 4. Category Performance Report
    // =========================================================================

    @Transactional(readOnly = true)
    public CategoryPerformanceReportDto getCategoryPerformanceReport(
            LocalDate startDateParam,
            LocalDate endDateParam
    ) {
        DateRange range = resolveAndValidateDateRange(startDateParam, endDateParam);
        LocalDateTime startDt = range.startDate().atStartOfDay();
        LocalDateTime endDt = range.endDate().plusDays(1).atStartOfDay();

        List<Object[]> rows = orderItemRepository.aggregateCategoryPerformance(startDt, endDt);

        long totalQuantity = 0L;
        BigDecimal totalSales = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        List<CategoryPerformanceReportDto.CategoryStat> stats = new ArrayList<>();

        if (rows != null) {
            for (Object[] row : rows) {
                long qty = toLong(row[1]);
                BigDecimal amount = safeMoney(toBigDecimal(row[2]));
                totalQuantity += qty;
                totalSales = totalSales.add(amount);
            }

            for (Object[] row : rows) {
                String catName = row[0] != null ? row[0].toString() : "General";
                long qty = toLong(row[1]);
                BigDecimal amount = safeMoney(toBigDecimal(row[2]));
                long orderCount = toLong(row[3]);

                BigDecimal pct = totalSales.compareTo(BigDecimal.ZERO) > 0
                        ? amount.multiply(HUNDRED).divide(totalSales, 2, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

                stats.add(CategoryPerformanceReportDto.CategoryStat.builder()
                        .categoryName(catName)
                        .quantitySold(qty)
                        .successfulSalesAmount(amount)
                        .orderCount(orderCount)
                        .percentageContribution(pct)
                        .build());
            }
        }

        return CategoryPerformanceReportDto.builder()
                .startDate(range.startDate())
                .endDate(range.endDate())
                .timezone(CanteenBusinessRuleService.CANTEEN_TIMEZONE.getId())
                .totalQuantitySold(totalQuantity)
                .totalSalesAmount(totalSales.setScale(2, RoundingMode.HALF_UP))
                .categories(stats)
                .build();
    }

    // =========================================================================
    // 5. Inventory Report (Reusing FoodItem & StockAuditLog)
    // =========================================================================

    @Transactional(readOnly = true)
    public InventoryReportDto getInventoryReport(int threshold) {
        if (threshold < 0) {
            throw new InvalidOperationException("Inventory threshold must not be negative.");
        }

        List<FoodItem> allActive = foodItemRepository.findByActiveTrueOrderByAvailableStockAscFoodNameAsc();
        List<FoodItemDto> activeDtos = new ArrayList<>();
        List<FoodItemDto> lowStockDtos = new ArrayList<>();
        List<FoodItemDto> outOfStockDtos = new ArrayList<>();
        long totalUnits = 0L;
        long inStockCount = 0L;

        if (allActive != null) {
            for (FoodItem item : allActive) {
                FoodItemDto dto = foodItemService.mapToDto(item);
                activeDtos.add(dto);
                int stock = item.getAvailableStock() != null ? item.getAvailableStock() : 0;
                totalUnits += stock;

                if (stock == 0) {
                    outOfStockDtos.add(dto);
                } else if (stock <= threshold) {
                    lowStockDtos.add(dto);
                } else {
                    inStockCount++;
                }
            }
        }

        List<StockAuditLogDto> adjustments = stockAuditLogRepository != null
                ? stockAuditLogRepository.findTop20ByOrderByAdjustedAtDescIdDesc().stream()
                        .map(StockAuditLogDto::fromEntity)
                        .toList()
                : List.of();
        long auditCount = stockAuditLogRepository != null ? stockAuditLogRepository.count() : 0L;

        return InventoryReportDto.builder()
                .lowStockThreshold(threshold)
                .timezone(CanteenBusinessRuleService.CANTEEN_TIMEZONE.getId())
                .generatedAt(ZonedDateTime.now(CanteenBusinessRuleService.CANTEEN_TIMEZONE).toLocalDateTime())
                .totalActiveItems(activeDtos.size())
                .inStockCount(inStockCount)
                .lowStockCount(lowStockDtos.size())
                .outOfStockCount(outOfStockDtos.size())
                .totalStockUnitsAvailable(totalUnits)
                .totalStockAdjustmentsCount(auditCount)
                .activeFoodItems(activeDtos)
                .lowStockItems(lowStockDtos)
                .outOfStockItems(outOfStockDtos)
                .recentStockAdjustments(adjustments)
                .build();
    }

    // =========================================================================
    // 6. CSV Export Generators (Safe escaping, no PII/secrets exposed)
    // =========================================================================

    @Transactional(readOnly = true)
    public String exportSalesReportCsv(LocalDate startDate, LocalDate endDate, String groupBy, PaymentStatus paymentStatus) {
        SalesReportDto report = getSalesReport(startDate, endDate, groupBy, paymentStatus);
        StringBuilder sb = new StringBuilder();
        CsvExportUtil.appendRow(sb, List.of(
                "Period", "Period Start", "Period End", "Successful Revenue (INR)", "Captured Payments", "Total Orders"
        ));
        if (report.getGroupedRevenue() != null) {
            for (SalesReportDto.SalesPeriodDto row : report.getGroupedRevenue()) {
                CsvExportUtil.appendRow(sb, List.of(
                        row.getPeriodLabel(),
                        CsvExportUtil.formatDate(row.getPeriodStart()),
                        CsvExportUtil.formatDate(row.getPeriodEnd()),
                        CsvExportUtil.formatMoney(row.getRevenue()),
                        String.valueOf(row.getCapturedPaymentCount()),
                        String.valueOf(row.getOrderCount())
                ));
            }
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public String exportOrderReportCsv(LocalDate startDate, LocalDate endDate, OrderStatus orderStatus, PaymentStatus paymentStatus) {
        DateRange range = resolveAndValidateDateRange(startDate, endDate);
        LocalDateTime startDt = range.startDate().atStartOfDay();
        LocalDateTime endDt = range.endDate().plusDays(1).atStartOfDay();

        StringBuilder sb = new StringBuilder();
        CsvExportUtil.appendRow(sb, List.of(
                "Order Number", "Pickup Token", "Order Date", "Member ID", "Role",
                "Order Status", "Payment Status", "Subtotal (INR)", "Tax (INR)", "Total Amount (INR)"
        ));

        int page = 0;
        Page<OrderDto> slice;
        do {
            Pageable pageable = PageRequest.of(page++, 200, Sort.by("orderDate").descending());
            slice = orderRepository.filterOrdersAdmin(
                    orderStatus, paymentStatus, startDt, endDt, null, null, null, pageable
            ).map(OrderDto::fromEntity);

            for (OrderDto ord : slice.getContent()) {
                CsvExportUtil.appendRow(sb, List.of(
                        ord.getOrderNumber() != null ? ord.getOrderNumber() : "",
                        ord.getTokenNumber() != null ? ord.getTokenNumber() : "",
                        CsvExportUtil.formatDateTime(ord.getOrderDate()),
                        ord.getUserRegistrationId() != null ? ord.getUserRegistrationId() : "",
                        ord.getUserRole() != null ? ord.getUserRole() : "",
                        ord.getOrderStatus() != null ? ord.getOrderStatus().name() : "",
                        ord.getPaymentStatus() != null ? ord.getPaymentStatus().name() : "",
                        CsvExportUtil.formatMoney(ord.getSubtotal()),
                        CsvExportUtil.formatMoney(ord.getTax()),
                        CsvExportUtil.formatMoney(ord.getTotalAmount())
                ));
            }
        } while (slice.hasNext());

        return sb.toString();
    }

    @Transactional(readOnly = true)
    public String exportPopularFoodsCsv(LocalDate startDate, LocalDate endDate, String sortBy, int limit) {
        PopularFoodReportDto report = getPopularFoodsReport(startDate, endDate, sortBy, limit);
        StringBuilder sb = new StringBuilder();
        CsvExportUtil.appendRow(sb, List.of(
                "Rank", "Food Item Name", "Category", "Quantity Sold", "Orders Count", "Avg Unit Price (INR)", "Total Sales (INR)"
        ));
        if (report.getItems() != null) {
            for (PopularFoodReportDto.PopularFoodItemStat item : report.getItems()) {
                CsvExportUtil.appendRow(sb, List.of(
                        String.valueOf(item.getRank()),
                        item.getFoodName(),
                        item.getCategoryName(),
                        String.valueOf(item.getTotalQuantitySold()),
                        String.valueOf(item.getOrderCount()),
                        CsvExportUtil.formatMoney(item.getAverageUnitPrice()),
                        CsvExportUtil.formatMoney(item.getTotalSalesAmount())
                ));
            }
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public String exportInventoryReportCsv(int threshold) {
        InventoryReportDto report = getInventoryReport(threshold);
        StringBuilder sb = new StringBuilder();
        CsvExportUtil.appendRow(sb, List.of(
                "Food ID", "Food Name", "Category", "Price (INR)", "Current Stock", "Stock Status", "Meal Type", "Available Today"
        ));
        if (report.getActiveFoodItems() != null) {
            for (FoodItemDto item : report.getActiveFoodItems()) {
                int stock = item.getAvailableStock() != null ? item.getAvailableStock() : 0;
                String statusLabel = stock == 0 ? "OUT_OF_STOCK" : (stock <= threshold ? "LOW_STOCK" : "IN_STOCK");
                CsvExportUtil.appendRow(sb, List.of(
                        item.getId() != null ? item.getId().toString() : "",
                        item.getFoodName() != null ? item.getFoodName() : "",
                        item.getCategoryName() != null ? item.getCategoryName() : "",
                        CsvExportUtil.formatMoney(item.getPrice()),
                        String.valueOf(stock),
                        statusLabel,
                        item.getMealType() != null ? item.getMealType().name() : "",
                        String.valueOf(item.isAvailableToday())
                ));
            }
        }
        return sb.toString();
    }

    // =========================================================================
    // Helpers
    // =========================================================================

    private record DateRange(LocalDate startDate, LocalDate endDate) {
    }

    private static class DailySalesBucket {
        BigDecimal revenue = BigDecimal.ZERO;
        long capturedCount = 0L;
        long orderCount = 0L;
    }

    private DateRange resolveAndValidateDateRange(LocalDate startDateParam, LocalDate endDateParam) {
        LocalDate today = LocalDate.now(CanteenBusinessRuleService.CANTEEN_TIMEZONE);
        LocalDate end = endDateParam != null ? endDateParam : today;
        LocalDate start = startDateParam != null ? startDateParam : end.minusDays(29);

        if (start.isAfter(end)) {
            throw new InvalidOperationException("Invalid date range: startDate cannot be after endDate.");
        }
        return new DateRange(start, end);
    }

    private List<SalesReportDto.SalesPeriodDto> buildGroupedSeries(
            Map<LocalDate, DailySalesBucket> dailyMap,
            ReportGrouping grouping
    ) {
        if (dailyMap.isEmpty()) {
            return List.of();
        }

        if (grouping == ReportGrouping.DAILY) {
            return dailyMap.entrySet().stream()
                    .map(e -> SalesReportDto.SalesPeriodDto.builder()
                            .periodLabel(e.getKey().toString())
                            .periodStart(e.getKey())
                            .periodEnd(e.getKey())
                            .revenue(safeMoney(e.getValue().revenue))
                            .capturedPaymentCount(e.getValue().capturedCount)
                            .orderCount(e.getValue().orderCount)
                            .build())
                    .toList();
        }

        Map<LocalDate, DailySalesBucket> periodBuckets = new TreeMap<>();
        Map<LocalDate, String> labels = new HashMap<>();
        Map<LocalDate, LocalDate> periodEnds = new HashMap<>();

        if (grouping == ReportGrouping.WEEKLY) {
            WeekFields iso = WeekFields.ISO;
            for (var entry : dailyMap.entrySet()) {
                LocalDate date = entry.getKey();
                LocalDate weekStart = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                LocalDate weekEnd = weekStart.plusDays(6);
                int weekYear = date.get(iso.weekBasedYear());
                int weekNum = date.get(iso.weekOfWeekBasedYear());

                labels.putIfAbsent(weekStart, String.format("%d-W%02d", weekYear, weekNum));
                periodEnds.putIfAbsent(weekStart, weekEnd);

                DailySalesBucket agg = periodBuckets.computeIfAbsent(weekStart, k -> new DailySalesBucket());
                agg.revenue = agg.revenue.add(entry.getValue().revenue);
                agg.capturedCount += entry.getValue().capturedCount;
                agg.orderCount += entry.getValue().orderCount;
            }
        } else {
            for (var entry : dailyMap.entrySet()) {
                LocalDate date = entry.getKey();
                YearMonth ym = YearMonth.from(date);
                LocalDate monthStart = ym.atDay(1);

                labels.putIfAbsent(monthStart, ym.toString());
                periodEnds.putIfAbsent(monthStart, ym.atEndOfMonth());

                DailySalesBucket agg = periodBuckets.computeIfAbsent(monthStart, k -> new DailySalesBucket());
                agg.revenue = agg.revenue.add(entry.getValue().revenue);
                agg.capturedCount += entry.getValue().capturedCount;
                agg.orderCount += entry.getValue().orderCount;
            }
        }

        return periodBuckets.entrySet().stream()
                .map(e -> SalesReportDto.SalesPeriodDto.builder()
                        .periodLabel(labels.get(e.getKey()))
                        .periodStart(e.getKey())
                        .periodEnd(periodEnds.get(e.getKey()))
                        .revenue(safeMoney(e.getValue().revenue))
                        .capturedPaymentCount(e.getValue().capturedCount)
                        .orderCount(e.getValue().orderCount)
                        .build())
                .toList();
    }

    private BigDecimal safeMoney(BigDecimal val) {
        return (val != null ? val : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private long toLong(Object val) {
        return val instanceof Number n ? n.longValue() : 0L;
    }

    private BigDecimal toBigDecimal(Object val) {
        if (val instanceof BigDecimal bd) return bd;
        if (val instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        return BigDecimal.ZERO;
    }

    private LocalDate toLocalDate(Object val) {
        if (val == null) return null;
        if (val instanceof LocalDate ld) return ld;
        if (val instanceof java.sql.Date sd) return sd.toLocalDate();
        if (val instanceof LocalDateTime ldt) return ldt.toLocalDate();
        if (val instanceof java.sql.Timestamp ts) return ts.toLocalDateTime().toLocalDate();
        return LocalDate.parse(val.toString().substring(0, 10));
    }
}
