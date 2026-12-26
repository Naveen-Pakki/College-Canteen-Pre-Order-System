package com.pragati.canteen.controller;

import com.pragati.canteen.dto.ApiResponse;
import com.pragati.canteen.dto.OrderDto;
import com.pragati.canteen.dto.OrderPaymentStatusDto;
import com.pragati.canteen.dto.OrderPlacementRequest;
import com.pragati.canteen.dto.OrderStatusHistoryDto;
import com.pragati.canteen.dto.OrderTicketDto;
import com.pragati.canteen.dto.OrderTrackingDto;
import com.pragati.canteen.service.OrderService;
import com.pragati.canteen.service.OrderStatusHistoryService;
import com.pragati.canteen.service.PaymentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * REST Controller for Student and Faculty order management:
 * placing orders from cart, tracking lifecycle, viewing digital tickets,
 * and cancelling orders.
 */
@Slf4j
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final PaymentService paymentService;
    private final OrderStatusHistoryService orderStatusHistoryService;

    /**
     * Converts the authenticated user's cart into an active order with inventory reservation.
     * Supports optional X-Idempotency-Key header for duplicate request protection.
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderDto>> placeOrder(
            @RequestHeader(value = "X-Idempotency-Key", required = false) String headerIdempotencyKey,
            @Valid @RequestBody(required = false) OrderPlacementRequest request
    ) {
        OrderPlacementRequest req = (request != null) ? request : new OrderPlacementRequest();
        if (headerIdempotencyKey != null && !headerIdempotencyKey.trim().isEmpty() && req.getIdempotencyKey() == null) {
            req.setIdempotencyKey(headerIdempotencyKey.trim());
        }

        OrderDto order = orderService.placeOrder(req);
        return ResponseEntity.status(HttpStatus.CREATED).body(
                ApiResponse.success("Order placed successfully. Pickup token: " + order.getTokenNumber(), order)
        );
    }

    /**
     * Retrieves paginated order history for the authenticated user with configurable sorting.
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<Page<OrderDto>>> getMyOrders(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "orderDate") String sortBy,
            @RequestParam(defaultValue = "desc") String direction
    ) {
        Sort sort = "asc".equalsIgnoreCase(direction) ? Sort.by(sortBy).ascending() : Sort.by(sortBy).descending();
        Pageable pageable = PageRequest.of(page, size, sort);
        Page<OrderDto> orders = orderService.getUserOrders(pageable);
        return ResponseEntity.ok(ApiResponse.success("Fetched user orders successfully.", orders));
    }

    /**
     * Retrieves an order by its numeric ID with strict account isolation.
     */
    @GetMapping("/{orderId}")
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderDto>> getOrderById(@PathVariable Long orderId) {
        OrderDto order = orderService.getOrderById(orderId);
        return ResponseEntity.ok(ApiResponse.success("Order fetched successfully.", order));
    }

    /**
     * Retrieves the digital pickup ticket for an order.
     */
    @GetMapping("/{orderId}/ticket")
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderTicketDto>> getOrderTicket(@PathVariable Long orderId) {
        OrderTicketDto ticket = orderService.getOrderTicket(orderId);
        return ResponseEntity.ok(ApiResponse.success("Digital ticket retrieved successfully.", ticket));
    }

    /**
     * Retrieves the real-time payment status and checkout expiry for an order.
     */
    @GetMapping("/{orderId}/payment-status")
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderPaymentStatusDto>> getOrderPaymentStatus(@PathVariable Long orderId) {
        OrderPaymentStatusDto status = paymentService.getOrderPaymentStatus(orderId);
        return ResponseEntity.ok(ApiResponse.success("Payment status retrieved successfully.", status));
    }

    /**
     * Retrieves the immutable chronological status transition timeline for an order.
     */
    @GetMapping("/{orderId}/timeline")
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<java.util.List<OrderStatusHistoryDto>>> getOrderTimeline(@PathVariable Long orderId) {
        java.util.List<OrderStatusHistoryDto> timeline = orderStatusHistoryService.getOrderTimeline(orderId);
        return ResponseEntity.ok(ApiResponse.success("Order status timeline retrieved successfully.", timeline));
    }

    /**
     * Retrieves the complete order tracking view (details, items, ticket, stage progression, timeline).
     */
    @GetMapping("/{orderId}/tracking")
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderTrackingDto>> getOrderTracking(@PathVariable Long orderId) {
        OrderTrackingDto tracking = orderStatusHistoryService.getOrderTracking(orderId);
        return ResponseEntity.ok(ApiResponse.success("Order tracking details retrieved successfully.", tracking));
    }

    /**
     * Cancels an order and restores reserved stock exactly once.
     */
    @PostMapping("/{orderId}/cancel")
    @PreAuthorize("hasAnyRole('STUDENT', 'FACULTY', 'ADMIN')")
    public ResponseEntity<ApiResponse<OrderDto>> cancelOrder(
            @PathVariable Long orderId,
            @RequestBody(required = false) Map<String, String> body
    ) {
        String reason = (body != null) ? body.get("reason") : null;
        OrderDto cancelled = orderService.cancelOrder(orderId, reason);
        return ResponseEntity.ok(ApiResponse.success("Order cancelled successfully. Reserved stock has been restored.", cancelled));
    }
}

