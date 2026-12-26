package com.pragati.canteen.controller;

import com.pragati.canteen.dto.ApiResponse;
import com.pragati.canteen.dto.OrderDto;
import com.pragati.canteen.dto.OrderStatusUpdateRequest;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

/**
 * REST Controller for Admin order management:
 * full orders ledger, stage progression, digital ticket verification,
 * and unpaid order expiration sweep.
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/orders")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminOrderController {

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "orderDate", "totalAmount", "orderNumber", "orderStatus", "paymentStatus", "createdAt", "tokenNumber"
    );

    private final OrderService orderService;

    /**
     * Lists and searches all orders across the campus with optional status, payment status,
     * date range, customer account, and text filters.
     */
    @GetMapping
    public ResponseEntity<ApiResponse<Page<OrderDto>>> getAllOrders(
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String registrationId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(defaultValue = "orderDate") String sortBy,
            @RequestParam(defaultValue = "desc") String direction
    ) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidOperationException("Invalid pagination parameters: page must be >= 0 and size between 1 and 100.");
        }
        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new InvalidOperationException("Invalid sortBy field: " + sortBy);
        }

        Sort sort = "asc".equalsIgnoreCase(direction) ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);
        Page<OrderDto> orders = orderService.getAllOrdersAdmin(
                status, paymentStatus, startDate, endDate, userId, registrationId, search, pageable
        );
        return ResponseEntity.ok(ApiResponse.success("Admin orders fetched successfully.", orders));
    }

    /**
     * Retrieves full order details and payment history by ID for administration.
     */
    @GetMapping("/{orderId}")
    public ResponseEntity<ApiResponse<OrderDto>> getOrderById(@PathVariable Long orderId) {
        OrderDto order = orderService.getOrderDetailsAdmin(orderId);
        return ResponseEntity.ok(ApiResponse.success("Order details fetched successfully.", order));
    }

    /**
     * Advances or updates an order's lifecycle stage (e.g. CONFIRMED -> PREPARING -> READY_FOR_PICKUP -> COMPLETED).
     */
    @PatchMapping("/{orderId}/status")
    public ResponseEntity<ApiResponse<OrderDto>> updateOrderStatus(
            @PathVariable Long orderId,
            @Valid @RequestBody OrderStatusUpdateRequest request
    ) {
        OrderDto updated = orderService.updateOrderStatusByAdmin(orderId, request);
        return ResponseEntity.ok(ApiResponse.success("Order status updated to " + updated.getOrderStatus(), updated));
    }

    /**
     * Triggers a sweep to expire all unpaid orders past the 15-minute checkout window and restore inventory.
     */
    @PostMapping("/expire-unpaid")
    public ResponseEntity<ApiResponse<Map<String, Object>>> sweepExpiredOrders() {
        int count = orderService.expireUnpaidOrders();
        return ResponseEntity.ok(ApiResponse.success(
                "Expired orders sweep completed. " + count + " order(s) transitioned to EXPIRED and inventory restored.",
                Map.of("expiredCount", count)
        ));
    }
}

