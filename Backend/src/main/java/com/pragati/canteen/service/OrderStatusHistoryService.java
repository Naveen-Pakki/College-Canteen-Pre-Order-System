package com.pragati.canteen.service;

import com.pragati.canteen.dto.OrderStatusHistoryDto;
import com.pragati.canteen.dto.OrderTrackingDto;
import com.pragati.canteen.entity.Order;
import com.pragati.canteen.entity.OrderStatusHistory;
import com.pragati.canteen.entity.User;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.Role;
import com.pragati.canteen.exception.ResourceNotFoundException;
import com.pragati.canteen.repository.OrderRepository;
import com.pragati.canteen.repository.OrderStatusHistoryRepository;
import com.pragati.canteen.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Service managing immutable order status audit history and comprehensive
 * authenticated order tracking views for Students, Faculty, and Admins.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderStatusHistoryService {

    private final OrderStatusHistoryRepository statusHistoryRepository;
    private final OrderRepository orderRepository;
    private final UserRepository userRepository;

    /**
     * Records an immutable status transition entry in the order timeline.
     * Skips duplicate no-op transitions (previousStatus == newStatus).
     */
    @Transactional
    public OrderStatusHistory recordStatusChange(
            Order order,
            OrderStatus previousStatus,
            OrderStatus newStatus,
            String changedBy,
            String changedByRole,
            String remarks
    ) {
        if (order == null || newStatus == null) {
            return null;
        }
        if (previousStatus != null && previousStatus == newStatus) {
            return null;
        }

        String actor = (changedBy != null && !changedBy.trim().isEmpty()) ? changedBy.trim() : "SYSTEM";
        String role = (changedByRole != null && !changedByRole.trim().isEmpty()) ? changedByRole.trim() : "SYSTEM";

        OrderStatusHistory history = OrderStatusHistory.builder()
                .order(order)
                .previousStatus(previousStatus)
                .newStatus(newStatus)
                .changedBy(actor)
                .changedByRole(role)
                .changedAt(LocalDateTime.now())
                .remarks(remarks)
                .build();

        OrderStatusHistory saved = statusHistoryRepository.save(history);
        log.debug("Recorded status history for order {}: {} -> {} by {} ({})",
                order.getOrderNumber(), previousStatus, newStatus, actor, role);
        return saved;
    }

    /**
     * Retrieves the chronological status timeline for an order.
     * Enforces strict order ownership (Admin or owning Student/Faculty).
     */
    @Transactional(readOnly = true)
    public List<OrderStatusHistoryDto> getOrderTimeline(Long orderId) {
        User user = getCurrentAuthenticatedUser();
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order with ID " + orderId + " not found."));

        verifyOrderAccess(order, user);

        return statusHistoryRepository.findByOrderIdOrderByChangedAtAscIdAsc(orderId).stream()
                .map(OrderStatusHistoryDto::fromEntity)
                .collect(Collectors.toList());
    }

    /**
     * Retrieves full real-time tracking information (order metadata, items, ticket,
     * stage progress, and timeline) for an authenticated user's order.
     */
    @Transactional(readOnly = true)
    public OrderTrackingDto getOrderTracking(Long orderId) {
        User user = getCurrentAuthenticatedUser();
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order with ID " + orderId + " not found."));

        verifyOrderAccess(order, user);

        List<OrderStatusHistoryDto> timeline = statusHistoryRepository.findByOrderIdOrderByChangedAtAscIdAsc(orderId).stream()
                .map(OrderStatusHistoryDto::fromEntity)
                .collect(Collectors.toList());

        return OrderTrackingDto.from(order, timeline);
    }

    private User getCurrentAuthenticatedUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new BadCredentialsException("Authentication required: No valid authenticated user found in session.");
        }

        String username = auth.getName();
        return userRepository.findByRegistrationIdIgnoreCaseOrEmailIgnoreCase(username, username)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found in database: " + username));
    }

    private void verifyOrderAccess(Order order, User user) {
        if (user.getRole() == Role.ADMIN) {
            return;
        }
        if (order.getUser() == null || !order.getUser().getId().equals(user.getId())) {
            throw new AccessDeniedException("Access Denied: You do not have permission to track this order.");
        }
    }
}

