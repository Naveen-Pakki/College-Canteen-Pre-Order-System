package com.pragati.canteen.service;

import com.pragati.canteen.dto.*;
import com.pragati.canteen.entity.FoodItem;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.Role;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.repository.FoodItemRepository;
import com.pragati.canteen.repository.OrderRepository;
import com.pragati.canteen.repository.PaymentRepository;
import com.pragati.canteen.repository.StockAuditLogRepository;
import com.pragati.canteen.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Aggregated analytics and operational inventory overview service
 * for the Pragati University Canteen Admin Dashboard.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    public static final int DEFAULT_LOW_STOCK_THRESHOLD = 10;

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final FoodItemRepository foodItemRepository;
    private final StockAuditLogRepository stockAuditLogRepository;
    private final FoodItemService foodItemService;

    /**
     * Computes dashboard metrics in a single read-only transaction using database aggregation
     * and the university's local timezone (Asia/Kolkata).
     */
    @Transactional(readOnly = true)
    public AdminDashboardSummaryDto getDashboardSummary(Integer lowStockThreshold) {
        int threshold = lowStockThreshold != null ? lowStockThreshold : DEFAULT_LOW_STOCK_THRESHOLD;
        if (threshold < 0) {
            throw new InvalidOperationException("Low stock threshold must not be negative.");
        }

        ZonedDateTime campusNow = ZonedDateTime.now(CanteenBusinessRuleService.CANTEEN_TIMEZONE);
        LocalDate today = campusNow.toLocalDate();
        LocalDateTime startOfDay = today.atStartOfDay();
        LocalDateTime endOfDay = today.plusDays(1).atStartOfDay();

        // 1. Order counts
        long totalOrdersToday = orderRepository.countByOrderDateGreaterThanEqualAndOrderDateLessThan(startOfDay, endOfDay);

        Map<OrderStatus, Long> statusCounts = new EnumMap<>(OrderStatus.class);
        List<Object[]> groupedCounts = orderRepository.countOrdersGroupedByStatus();
        if (groupedCounts != null) {
            for (Object[] row : groupedCounts) {
                if (row != null && row.length >= 2 && row[0] instanceof OrderStatus status && row[1] instanceof Number count) {
                    statusCounts.put(status, count.longValue());
                }
            }
        }

        // 2. Revenue calculation (only captured SUCCESS payments, deduplicated per order)
        BigDecimal todaysRevenue = paymentRepository.calculateSuccessfulRevenueBetween(startOfDay, endOfDay);
        BigDecimal totalRevenue = paymentRepository.calculateTotalSuccessfulRevenue();

        // 3. User counts
        long totalStudents = userRepository.countByRole(Role.STUDENT);
        long totalFaculty = userRepository.countByRole(Role.FACULTY);
        long activeStudents = userRepository.countByRoleAndActiveTrue(Role.STUDENT);
        long activeFaculty = userRepository.countByRoleAndActiveTrue(Role.FACULTY);

        // 4. Inventory counts
        long totalActiveFoodItems = foodItemRepository.countByActiveTrue();
        long lowStockFoodItemCount = foodItemRepository.countByActiveTrueAndAvailableStockBetween(1, threshold);
        long outOfStockFoodItemCount = foodItemRepository.countByActiveTrueAndAvailableStock(0);

        return AdminDashboardSummaryDto.builder()
                .summaryDate(today)
                .timezone(CanteenBusinessRuleService.CANTEEN_TIMEZONE.getId())
                .generatedAt(campusNow.toLocalDateTime())
                .totalOrdersToday(totalOrdersToday)
                .pendingPaymentOrders(statusCounts.getOrDefault(OrderStatus.PENDING_PAYMENT, 0L))
                .confirmedOrders(statusCounts.getOrDefault(OrderStatus.CONFIRMED, 0L))
                .preparingOrders(statusCounts.getOrDefault(OrderStatus.PREPARING, 0L))
                .readyForPickupOrders(statusCounts.getOrDefault(OrderStatus.READY_FOR_PICKUP, 0L))
                .completedOrders(statusCounts.getOrDefault(OrderStatus.COMPLETED, 0L))
                .cancelledOrders(statusCounts.getOrDefault(OrderStatus.CANCELLED, 0L))
                .paymentFailedOrders(statusCounts.getOrDefault(OrderStatus.PAYMENT_FAILED, 0L))
                .expiredOrders(statusCounts.getOrDefault(OrderStatus.EXPIRED, 0L))
                .todaysSuccessfulRevenue(todaysRevenue != null ? todaysRevenue : BigDecimal.ZERO)
                .totalSuccessfulRevenue(totalRevenue != null ? totalRevenue : BigDecimal.ZERO)
                .totalRegisteredStudents(totalStudents)
                .totalRegisteredFaculty(totalFaculty)
                .activeStudents(activeStudents)
                .activeFaculty(activeFaculty)
                .totalActiveFoodItems(totalActiveFoodItems)
                .lowStockThreshold(threshold)
                .lowStockFoodItemCount(lowStockFoodItemCount)
                .outOfStockFoodItemCount(outOfStockFoodItemCount)
                .build();
    }

    /**
     * Retrieves categorized low-stock alerts, out-of-stock items, full stock overview,
     * and recent admin stock adjustments.
     */
    @Transactional(readOnly = true)
    public StockAlertsDto getStockAlerts(Integer thresholdParam) {
        int threshold = thresholdParam != null ? thresholdParam : DEFAULT_LOW_STOCK_THRESHOLD;
        if (threshold < 0) {
            throw new InvalidOperationException("Stock alert threshold must not be negative.");
        }

        List<FoodItem> allActive = foodItemRepository.findByActiveTrueOrderByAvailableStockAscFoodNameAsc();
        List<FoodItem> lowStock = foodItemRepository.findByActiveTrueAndAvailableStockBetweenOrderByAvailableStockAscFoodNameAsc(1, threshold);
        List<FoodItem> outOfStock = foodItemRepository.findByActiveTrueAndAvailableStockOrderByFoodNameAsc(0);

        List<FoodItemDto> allActiveDtos = allActive.stream().map(foodItemService::mapToDto).toList();
        List<FoodItemDto> lowStockDtos = lowStock.stream().map(foodItemService::mapToDto).toList();
        List<FoodItemDto> outOfStockDtos = outOfStock.stream().map(foodItemService::mapToDto).toList();

        long inStockCount = Math.max(0L, allActiveDtos.size() - lowStockDtos.size() - outOfStockDtos.size());

        List<StockAuditLogDto> recentAdjustments = stockAuditLogRepository != null
                ? stockAuditLogRepository.findTop20ByOrderByAdjustedAtDescIdDesc().stream()
                        .map(StockAuditLogDto::fromEntity)
                        .toList()
                : List.of();

        return StockAlertsDto.builder()
                .threshold(threshold)
                .totalActiveItems(allActiveDtos.size())
                .inStockCount(inStockCount)
                .lowStockCount(lowStockDtos.size())
                .outOfStockCount(outOfStockDtos.size())
                .lowStockItems(lowStockDtos)
                .outOfStockItems(outOfStockDtos)
                .stockOverview(allActiveDtos)
                .recentAdjustments(recentAdjustments)
                .build();
    }
}
