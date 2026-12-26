package com.pragati.canteen.service;

import com.pragati.canteen.config.MailProperties;
import com.pragati.canteen.dto.NotificationDto;
import com.pragati.canteen.entity.Notification;
import com.pragati.canteen.entity.Order;
import com.pragati.canteen.entity.User;
import com.pragati.canteen.enums.NotificationType;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import com.pragati.canteen.enums.Role;
import com.pragati.canteen.exception.ResourceNotFoundException;
import com.pragati.canteen.repository.NotificationRepository;
import com.pragati.canteen.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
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

@DisplayName("Module 6 - NotificationService Unit Tests")
class NotificationServiceTest {

    private NotificationService notificationService;
    private EmailNotificationService emailNotificationService;

    private final Map<Long, Notification> notifDb = new LinkedHashMap<>();
    private final Map<String, User> userDb = new HashMap<>();
    private long idSeq = 1L;

    private User studentUser;
    private User facultyUser;
    private Order studentOrder;
    private Order facultyOrder;

    private boolean mailSenderAttempted = false;

    @BeforeEach
    void setUp() {
        notifDb.clear();
        userDb.clear();
        idSeq = 1L;
        mailSenderAttempted = false;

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

        userDb.put("23a91a0501", studentUser);
        userDb.put("fac1024", facultyUser);

        studentOrder = Order.builder()
                .id(101L)
                .orderNumber("PU-2026-500001")
                .tokenNumber("TKT-05")
                .user(studentUser)
                .totalAmount(new BigDecimal("120.00"))
                .orderStatus(OrderStatus.CONFIRMED)
                .paymentStatus(PaymentStatus.SUCCESS)
                .build();

        facultyOrder = Order.builder()
                .id(102L)
                .orderNumber("PU-2026-500002")
                .tokenNumber("TKT-06")
                .user(facultyUser)
                .totalAmount(new BigDecimal("85.00"))
                .orderStatus(OrderStatus.CONFIRMED)
                .paymentStatus(PaymentStatus.SUCCESS)
                .build();

        MailProperties mailProps = new MailProperties();
        mailProps.setEnabled(true);
        mailProps.setFrom("noreply@pragati.edu.in");

        // Failing JavaMailSender proxy to verify non-fatal behavior when SMTP provider is down
        JavaMailSender failingMailSender = (JavaMailSender) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{JavaMailSender.class},
                (proxy, method, args) -> {
                    if ("send".equals(method.getName()) && args != null && args.length == 1 && args[0] instanceof SimpleMailMessage) {
                        mailSenderAttempted = true;
                        throw new MailSendException("SMTP server unavailable");
                    }
                    return null;
                }
        );

        ObjectProvider<JavaMailSender> mailProvider = new ObjectProvider<>() {
            @Override public JavaMailSender getObject(Object... args) { return failingMailSender; }
            @Override public JavaMailSender getIfAvailable() { return failingMailSender; }
            @Override public JavaMailSender getIfUnique() { return failingMailSender; }
            @Override public JavaMailSender getObject() { return failingMailSender; }
        };

        emailNotificationService = new EmailNotificationService(mailProvider, mailProps);
        notificationService = new NotificationService(createNotificationRepositoryProxy(), createUserRepositoryProxy(), emailNotificationService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void setAuthenticatedUser(String regId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(regId, "N/A", List.of())
        );
    }

    @Test
    @DisplayName("Creates notifications for payment and status events without throwing when SMTP fails")
    void testCreateOrderAndPaymentNotifications_EmailFailureNonFatal() {
        notificationService.notifyPaymentSuccess(studentOrder, "pay_Rzp123");
        notificationService.notifyOrderConfirmed(studentOrder);
        notificationService.notifyOrderPreparing(studentOrder);
        notificationService.notifyOrderReady(studentOrder);
        notificationService.notifyOrderCompleted(studentOrder);

        assertThat(mailSenderAttempted).isTrue();
        assertThat(notifDb).hasSize(5);

        setAuthenticatedUser("23A91A0501");
        List<NotificationDto> myNotifs = notificationService.getUserNotifications();
        assertThat(myNotifs).hasSize(5);
        assertThat(notificationService.getUnreadCount()).isEqualTo(5L);
    }

    @Test
    @DisplayName("Prevents duplicate notifications on repeated webhook or status events")
    void testDuplicateNotificationPrevention() {
        notificationService.notifyPaymentSuccess(studentOrder, "pay_1");
        notificationService.notifyPaymentSuccess(studentOrder, "pay_1");
        notificationService.notifyOrderConfirmed(studentOrder);
        notificationService.notifyOrderConfirmed(studentOrder);

        assertThat(notifDb).hasSize(2);
    }

    @Test
    @DisplayName("Enforces strict notification ownership: Faculty cannot see or mark Student notifications as read")
    void testNotificationOwnershipIsolation() {
        notificationService.notifyOrderConfirmed(studentOrder);
        notificationService.notifyOrderConfirmed(facultyOrder);

        setAuthenticatedUser("23A91A0501");
        List<NotificationDto> studentNotifs = notificationService.getUserNotifications();
        assertThat(studentNotifs).hasSize(1);
        assertThat(studentNotifs.get(0).getOrderNumber()).isEqualTo("PU-2026-500001");

        // Student tries to mark Faculty's notification (ID 2) as read -> 403 AccessDenied
        setAuthenticatedUser("23A91A0501");
        assertThatThrownBy(() -> notificationService.markAsRead(2L))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Access Denied");
    }

    @Test
    @DisplayName("Mark single notification as read sets isRead=true and readAt timestamp")
    void testMarkSingleNotificationAsRead() {
        notificationService.notifyOrderReady(studentOrder);

        setAuthenticatedUser("23A91A0501");
        assertThat(notificationService.getUnreadNotifications()).hasSize(1);

        NotificationDto readDto = notificationService.markAsRead(1L);
        assertThat(readDto.isRead()).isTrue();
        assertThat(readDto.getReadAt()).isNotNull();
        assertThat(notificationService.getUnreadNotifications()).isEmpty();
        assertThat(notificationService.getUnreadCount()).isZero();
    }

    @Test
    @DisplayName("Mark all notifications as read only updates authenticated user's notifications")
    void testMarkAllNotificationsAsRead_ScopedToUser() {
        notificationService.notifyPaymentSuccess(studentOrder, "pay_1");
        notificationService.notifyOrderConfirmed(studentOrder);
        notificationService.notifyOrderConfirmed(facultyOrder);

        setAuthenticatedUser("23A91A0501");
        int updated = notificationService.markAllAsRead();

        assertThat(updated).isEqualTo(2);
        assertThat(notificationService.getUnreadCount()).isZero();

        // Faculty's notification must remain unread
        setAuthenticatedUser("FAC1024");
        assertThat(notificationService.getUnreadCount()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Marks payment failure and cancellation notifications properly")
    void testPaymentFailedAndOrderCancelledNotifications() {
        notificationService.notifyPaymentFailed(studentOrder, "Insufficient funds");
        notificationService.notifyOrderCancelled(facultyOrder, "Out of stock");

        setAuthenticatedUser("23A91A0501");
        List<NotificationDto> sNotifs = notificationService.getUserNotifications();
        assertThat(sNotifs).hasSize(1);
        assertThat(sNotifs.get(0).getNotificationType()).isEqualTo(NotificationType.PAYMENT_FAILED);
        assertThat(sNotifs.get(0).getMessage()).contains("Insufficient funds");

        setAuthenticatedUser("FAC1024");
        List<NotificationDto> fNotifs = notificationService.getUserNotifications();
        assertThat(fNotifs).hasSize(1);
        assertThat(fNotifs.get(0).getNotificationType()).isEqualTo(NotificationType.ORDER_CANCELLED);
    }

    @Test
    @DisplayName("Marking non-existent notification throws ResourceNotFoundException")
    void testMarkNonExistentNotification_ThrowsNotFound() {
        setAuthenticatedUser("23A91A0501");

        assertThatThrownBy(() -> notificationService.markAsRead(999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // =========================================================================
    // Proxy Helpers
    // =========================================================================

    @SuppressWarnings("unchecked")
    private NotificationRepository createNotificationRepositoryProxy() {
        return (NotificationRepository) Proxy.newProxyInstance(
                getClass().getClassLoader(),
                new Class[]{NotificationRepository.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("save".equals(name)) {
                        Notification n = (Notification) args[0];
                        if (n.getId() == null) n.setId(idSeq++);
                        if (n.getCreatedAt() == null) n.setCreatedAt(LocalDateTime.now());
                        notifDb.put(n.getId(), n);
                        return n;
                    }
                    if ("findById".equals(name)) {
                        return Optional.ofNullable(notifDb.get(args[0]));
                    }
                    if ("existsByUserIdAndOrderIdAndNotificationType".equals(name)) {
                        Long uid = (Long) args[0];
                        Long oid = (Long) args[1];
                        NotificationType type = (NotificationType) args[2];
                        return notifDb.values().stream().anyMatch(n ->
                                n.getUser() != null && uid.equals(n.getUser().getId()) &&
                                n.getOrder() != null && oid.equals(n.getOrder().getId()) &&
                                type == n.getNotificationType()
                        );
                    }
                    if ("findByUserIdOrderByCreatedAtDescIdDesc".equals(name)) {
                        Long uid = (Long) args[0];
                        return notifDb.values().stream()
                                .filter(n -> n.getUser() != null && uid.equals(n.getUser().getId()))
                                .sorted(Comparator.comparing(Notification::getId).reversed())
                                .toList();
                    }
                    if ("findByUserIdAndIsReadFalseOrderByCreatedAtDescIdDesc".equals(name)) {
                        Long uid = (Long) args[0];
                        return notifDb.values().stream()
                                .filter(n -> n.getUser() != null && uid.equals(n.getUser().getId()) && !n.isRead())
                                .sorted(Comparator.comparing(Notification::getId).reversed())
                                .toList();
                    }
                    if ("countByUserIdAndIsReadFalse".equals(name)) {
                        Long uid = (Long) args[0];
                        return notifDb.values().stream()
                                .filter(n -> n.getUser() != null && uid.equals(n.getUser().getId()) && !n.isRead())
                                .count();
                    }
                    if ("markAllAsReadByUserId".equals(name)) {
                        Long uid = (Long) args[0];
                        LocalDateTime readAt = (LocalDateTime) args[1];
                        int count = 0;
                        for (Notification n : notifDb.values()) {
                            if (n.getUser() != null && uid.equals(n.getUser().getId()) && !n.isRead()) {
                                n.setRead(true);
                                n.setReadAt(readAt);
                                count++;
                            }
                        }
                        return count;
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
                (proxy, method, args) -> {
                    if ("findByRegistrationIdIgnoreCaseOrEmailIgnoreCase".equals(method.getName())) {
                        return Optional.ofNullable(userDb.get(((String) args[0]).toLowerCase()));
                    }
                    return null;
                }
        );
    }
}

