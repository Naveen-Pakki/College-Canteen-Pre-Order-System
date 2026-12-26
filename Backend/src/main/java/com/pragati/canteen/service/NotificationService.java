package com.pragati.canteen.service;

import com.pragati.canteen.dto.NotificationDto;
import com.pragati.canteen.entity.Notification;
import com.pragati.canteen.entity.Order;
import com.pragati.canteen.entity.User;
import com.pragati.canteen.enums.NotificationType;
import com.pragati.canteen.exception.ResourceNotFoundException;
import com.pragati.canteen.repository.NotificationRepository;
import com.pragati.canteen.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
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
 * Service managing in-app user notifications with strict ownership isolation,
 * idempotent duplicate prevention, and optional asynchronous email dispatch.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final EmailNotificationService emailNotificationService;

    /**
     * Creates a notification idempotently: prevents duplicates for repeated webhooks
     * or status updates targeting the same (user, order, notificationType).
     */
    @Transactional
    public Notification createNotificationIfAbsent(
            User user,
            Order order,
            NotificationType type,
            String title,
            String message
    ) {
        if (user == null || type == null) {
            return null;
        }

        if (order != null && order.getId() != null && user.getId() != null) {
            if (notificationRepository.existsByUserIdAndOrderIdAndNotificationType(user.getId(), order.getId(), type)) {
                log.debug("Skipped duplicate notification of type {} for userId={} orderId={}",
                        type, user.getId(), order.getId());
                return null;
            }
        }

        try {
            Notification notification = Notification.builder()
                    .user(user)
                    .order(order)
                    .notificationType(type)
                    .title(title)
                    .message(message)
                    .isRead(false)
                    .build();

            Notification saved = notificationRepository.save(notification);
            log.info("Created notification [{}] for user '{}' (order={})",
                    type, user.getRegistrationId(), order != null ? order.getOrderNumber() : "N/A");
            return saved;
        } catch (DataIntegrityViolationException ex) {
            log.debug("Duplicate notification prevented by unique constraint [type={}, userId={}, orderId={}]",
                    type, user.getId(), order != null ? order.getId() : null);
            return null;
        }
    }

    // -------------------------------------------------------------------
    // Domain Event Notification Hooks
    // -------------------------------------------------------------------

    @Transactional
    public void notifyPaymentSuccess(Order order, String razorpayPaymentId) {
        if (order == null || order.getUser() == null) {
            return;
        }
        String title = "Payment Successful - " + order.getOrderNumber();
        String msg = String.format(
                "Payment of Rs. %s for order %s (Token #%s) has been verified successfully.",
                order.getTotalAmount(), order.getOrderNumber(), order.getTokenNumber()
        );
        Notification created = createNotificationIfAbsent(
                order.getUser(), order, NotificationType.PAYMENT_SUCCESS, title, msg
        );
        if (created != null && emailNotificationService != null) {
            emailNotificationService.sendPaymentConfirmationEmail(order, razorpayPaymentId);
        }
    }

    @Transactional
    public void notifyOrderConfirmed(Order order) {
        if (order == null || order.getUser() == null) {
            return;
        }
        String title = "Order Confirmed! Token #" + order.getTokenNumber();
        String msg = String.format(
                "Your order %s has been confirmed and queued in the Pragati University canteen kitchen.",
                order.getOrderNumber()
        );
        Notification created = createNotificationIfAbsent(
                order.getUser(), order, NotificationType.ORDER_CONFIRMED, title, msg
        );
        if (created != null && emailNotificationService != null) {
            emailNotificationService.sendOrderConfirmationEmail(order);
        }
    }

    @Transactional
    public void notifyOrderPreparing(Order order) {
        if (order == null || order.getUser() == null) {
            return;
        }
        String title = "Preparing Your Order - Token #" + order.getTokenNumber();
        String msg = String.format(
                "The canteen chef has started preparing order %s. It will be ready shortly.",
                order.getOrderNumber()
        );
        createNotificationIfAbsent(order.getUser(), order, NotificationType.ORDER_PREPARING, title, msg);
    }

    @Transactional
    public void notifyOrderReady(Order order) {
        if (order == null || order.getUser() == null) {
            return;
        }
        String title = "Order Ready for Pickup! Token #" + order.getTokenNumber();
        String msg = String.format(
                "Order %s is packed and ready! Present Pickup Token #%s or your QR ticket at the counter.",
                order.getOrderNumber(), order.getTokenNumber()
        );
        Notification created = createNotificationIfAbsent(
                order.getUser(), order, NotificationType.ORDER_READY, title, msg
        );
        if (created != null && emailNotificationService != null) {
            emailNotificationService.sendOrderReadyForPickupEmail(order);
        }
    }

    @Transactional
    public void notifyOrderCompleted(Order order) {
        if (order == null || order.getUser() == null) {
            return;
        }
        String title = "Order Completed - " + order.getOrderNumber();
        String msg = String.format(
                "Order %s has been verified and delivered. Thank you for ordering with Pragati University Canteen!",
                order.getOrderNumber()
        );
        createNotificationIfAbsent(order.getUser(), order, NotificationType.ORDER_COMPLETED, title, msg);
    }

    @Transactional
    public void notifyPaymentFailed(Order order, String reason) {
        if (order == null || order.getUser() == null) {
            return;
        }
        String title = "Payment Failed - " + order.getOrderNumber();
        String detail = (reason != null && !reason.trim().isEmpty()) ? ": " + reason.trim() : ".";
        String msg = String.format(
                "Payment for order %s could not be completed%s Any reserved stock has been released.",
                order.getOrderNumber(), detail
        );
        createNotificationIfAbsent(order.getUser(), order, NotificationType.PAYMENT_FAILED, title, msg);
    }

    @Transactional
    public void notifyOrderCancelled(Order order, String reason) {
        if (order == null || order.getUser() == null) {
            return;
        }
        String title = "Order Cancelled - " + order.getOrderNumber();
        String detail = (reason != null && !reason.trim().isEmpty()) ? " Reason: " + reason.trim() : "";
        String msg = String.format("Order %s has been cancelled.%s", order.getOrderNumber(), detail);
        createNotificationIfAbsent(order.getUser(), order, NotificationType.ORDER_CANCELLED, title, msg);
    }

    // -------------------------------------------------------------------
    // Authenticated User Notification Queries & Read State Management
    // -------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<NotificationDto> getUserNotifications() {
        User currentUser = getCurrentAuthenticatedUser();
        return notificationRepository.findByUserIdOrderByCreatedAtDescIdDesc(currentUser.getId()).stream()
                .map(NotificationDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> getUnreadNotifications() {
        User currentUser = getCurrentAuthenticatedUser();
        return notificationRepository.findByUserIdAndIsReadFalseOrderByCreatedAtDescIdDesc(currentUser.getId()).stream()
                .map(NotificationDto::fromEntity)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public long getUnreadCount() {
        User currentUser = getCurrentAuthenticatedUser();
        return notificationRepository.countByUserIdAndIsReadFalse(currentUser.getId());
    }

    /**
     * Marks a single notification as read, strictly enforcing ownership.
     * Prevents users from accessing or modifying another user's notification.
     */
    @Transactional
    public NotificationDto markAsRead(Long notificationId) {
        User currentUser = getCurrentAuthenticatedUser();
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification with ID " + notificationId + " not found."));

        if (notification.getUser() == null || !notification.getUser().getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Access Denied: You do not have permission to access or update this notification.");
        }

        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(LocalDateTime.now());
            notification = notificationRepository.save(notification);
        }

        return NotificationDto.fromEntity(notification);
    }

    /**
     * Marks all unread notifications belonging to the authenticated caller as read.
     */
    @Transactional
    public int markAllAsRead() {
        User currentUser = getCurrentAuthenticatedUser();
        int updated = notificationRepository.markAllAsReadByUserId(currentUser.getId(), LocalDateTime.now());
        log.info("Marked {} notifications as read for user '{}'", updated, currentUser.getRegistrationId());
        return updated;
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
}

