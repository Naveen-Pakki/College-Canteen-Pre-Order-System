package com.pragati.canteen.service;

import com.pragati.canteen.config.MailProperties;
import com.pragati.canteen.entity.Order;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Optional asynchronous SMTP email notification service.
 * Never fails order placement or payment processing if SMTP is unconfigured or unavailable.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailNotificationService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final MailProperties mailProperties;

    /**
     * Sends an asynchronous order confirmation email with pickup token details.
     */
    @Async
    public void sendOrderConfirmationEmail(Order order) {
        if (order == null || order.getUser() == null) {
            return;
        }
        String subject = "Order Confirmed (" + order.getOrderNumber() + ") - Token #" + order.getTokenNumber();
        String body = String.format(
                "Dear %s,%n%n" +
                "Your food pre-order at Pragati University Canteen has been confirmed!%n%n" +
                "Order Number: %s%n" +
                "Pickup Token: %s%n" +
                "Total Amount: Rs. %s%n%n" +
                "You can track your preparation status in the Orders portal.%n%n" +
                "Regards,%nPragati University Canteen",
                order.getUser().getFullName(),
                order.getOrderNumber(),
                order.getTokenNumber(),
                order.getTotalAmount()
        );
        sendEmailSafely(order.getUser().getEmail(), subject, body, "ORDER_CONFIRMED", order.getOrderNumber());
    }

    /**
     * Sends an asynchronous payment confirmation email.
     */
    @Async
    public void sendPaymentConfirmationEmail(Order order, String razorpayPaymentId) {
        if (order == null || order.getUser() == null) {
            return;
        }
        String subject = "Payment Received for Order " + order.getOrderNumber();
        String body = String.format(
                "Dear %s,%n%n" +
                "We have successfully received your payment of Rs. %s for order %s.%n" +
                "Transaction Reference: %s%n" +
                "Pickup Token: %s%n%n" +
                "Regards,%nPragati University Canteen",
                order.getUser().getFullName(),
                order.getTotalAmount(),
                order.getOrderNumber(),
                razorpayPaymentId != null ? razorpayPaymentId : "Verified",
                order.getTokenNumber()
        );
        sendEmailSafely(order.getUser().getEmail(), subject, body, "PAYMENT_SUCCESS", order.getOrderNumber());
    }

    /**
     * Sends an asynchronous notification email when the order is ready for pickup.
     */
    @Async
    public void sendOrderReadyForPickupEmail(Order order) {
        if (order == null || order.getUser() == null) {
            return;
        }
        String subject = "Order Ready for Pickup! Token #" + order.getTokenNumber();
        String body = String.format(
                "Dear %s,%n%n" +
                "Great news! Your order (%s) is freshly prepared and ready for pickup at the Pragati University Canteen counter.%n" +
                "Please present Pickup Token #%s or your Digital Ticket QR code.%n%n" +
                "Regards,%nPragati University Canteen",
                order.getUser().getFullName(),
                order.getOrderNumber(),
                order.getTokenNumber()
        );
        sendEmailSafely(order.getUser().getEmail(), subject, body, "ORDER_READY", order.getOrderNumber());
    }

    private void sendEmailSafely(String toEmail, String subject, String body, String eventType, String orderNumber) {
        if (!mailProperties.isEnabled()) {
            log.debug("Email disabled (canteen.mail.enabled=false). Skipped {} email for order {}", eventType, orderNumber);
            return;
        }

        if (toEmail == null || toEmail.trim().isEmpty()) {
            log.warn("Cannot send {} email for order {}: recipient email is blank.", eventType, orderNumber);
            return;
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.warn("JavaMailSender bean is unavailable (SMTP host not configured). Skipped {} email for order {}",
                    eventType, orderNumber);
            return;
        }

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(mailProperties.getFrom());
            message.setTo(toEmail.trim());
            message.setSubject(subject);
            message.setText(body);
            mailSender.send(message);
            log.info("Sent {} email to '{}' for order {}", eventType, toEmail, orderNumber);
        } catch (Exception ex) {
            // Never propagate SMTP provider errors back into order/payment flows
            log.error("Failed to send {} email for order {} (non-fatal): {}", eventType, orderNumber, ex.getMessage());
        }
    }
}

