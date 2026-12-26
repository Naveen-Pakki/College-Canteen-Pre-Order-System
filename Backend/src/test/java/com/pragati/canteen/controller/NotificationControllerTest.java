package com.pragati.canteen.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.pragati.canteen.dto.NotificationDto;
import com.pragati.canteen.enums.NotificationType;
import com.pragati.canteen.exception.GlobalExceptionHandler;
import com.pragati.canteen.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Module 6 - NotificationController REST API Tests")
class NotificationControllerTest {

    private MockMvc mockMvc;

    private static class StubNotificationService extends NotificationService {
        public StubNotificationService() {
            super(null, null, null);
        }

        @Override
        public List<NotificationDto> getUserNotifications() {
            return List.of(
                    NotificationDto.builder()
                            .id(1L)
                            .userId(10L)
                            .orderId(100L)
                            .orderNumber("PU-2026-001042")
                            .tokenNumber("TKT-42")
                            .title("Order Ready for Pickup! Token #TKT-42")
                            .message("Your order is packed and ready.")
                            .notificationType(NotificationType.ORDER_READY)
                            .isRead(false)
                            .createdAt(LocalDateTime.now())
                            .build()
            );
        }

        @Override
        public List<NotificationDto> getUnreadNotifications() {
            return getUserNotifications();
        }

        @Override
        public long getUnreadCount() {
            return 1L;
        }

        @Override
        public NotificationDto markAsRead(Long notificationId) {
            if (notificationId == 999L) {
                throw new AccessDeniedException("Access Denied: You do not have permission to access or update this notification.");
            }
            return NotificationDto.builder()
                    .id(notificationId)
                    .userId(10L)
                    .orderId(100L)
                    .orderNumber("PU-2026-001042")
                    .title("Order Ready for Pickup! Token #TKT-42")
                    .notificationType(NotificationType.ORDER_READY)
                    .isRead(true)
                    .readAt(LocalDateTime.now())
                    .build();
        }

        @Override
        public int markAllAsRead() {
            return 3;
        }
    }

    @BeforeEach
    void setUp() {
        NotificationController controller = new NotificationController(new StubNotificationService());

        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        MappingJackson2HttpMessageConverter converter = new MappingJackson2HttpMessageConverter(mapper);

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setMessageConverters(converter)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/notifications returns authenticated user's notifications")
    void testGetMyNotifications() throws Exception {
        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data[0].notificationType").value("ORDER_READY"))
                .andExpect(jsonPath("$.data[0].isRead").value(false));
    }

    @Test
    @DisplayName("GET /api/notifications/unread returns only unread notifications")
    void testGetUnreadNotifications() throws Exception {
        mockMvc.perform(get("/api/notifications/unread"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    @DisplayName("GET /api/notifications/unread-count returns unread badge count")
    void testGetUnreadCount() throws Exception {
        mockMvc.perform(get("/api/notifications/unread-count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.unreadCount").value(1));
    }

    @Test
    @DisplayName("PATCH /api/notifications/{id}/read marks notification as read")
    void testMarkAsRead() throws Exception {
        mockMvc.perform(patch("/api/notifications/1/read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.isRead").value(true));
    }

    @Test
    @DisplayName("PATCH /api/notifications/{id}/read returns 403 Forbidden for another user's notification")
    void testMarkAsRead_Unauthorized_Returns403() throws Exception {
        mockMvc.perform(patch("/api/notifications/999/read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    @DisplayName("PATCH /api/notifications/read-all marks all caller notifications as read")
    void testMarkAllAsRead() throws Exception {
        mockMvc.perform(patch("/api/notifications/read-all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.updatedCount").value(3));
    }
}

