package com.pragati.canteen.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.pragati.canteen.dto.*;
import com.pragati.canteen.enums.Role;
import com.pragati.canteen.exception.GlobalExceptionHandler;
import com.pragati.canteen.service.AdminDashboardService;
import com.pragati.canteen.service.AdminUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@DisplayName("Module 7 - AdminDashboardController & AdminUserController REST Tests")
class AdminDashboardAndUserControllerTest {

    private MockMvc dashboardMockMvc;
    private MockMvc userMockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

    private static class StubAdminDashboardService extends AdminDashboardService {
        public StubAdminDashboardService() {
            super(null, null, null, null, null, null);
        }

        @Override
        public AdminDashboardSummaryDto getDashboardSummary(Integer lowStockThreshold) {
            if (lowStockThreshold != null && lowStockThreshold < 0) {
                throw new com.pragati.canteen.exception.InvalidOperationException("Low stock threshold must not be negative.");
            }
            return AdminDashboardSummaryDto.builder()
                    .summaryDate(LocalDate.now())
                    .timezone("Asia/Kolkata")
                    .generatedAt(LocalDateTime.now())
                    .totalOrdersToday(12L)
                    .pendingPaymentOrders(2L)
                    .confirmedOrders(3L)
                    .preparingOrders(2L)
                    .readyForPickupOrders(1L)
                    .completedOrders(4L)
                    .cancelledOrders(0L)
                    .todaysSuccessfulRevenue(new BigDecimal("1840.50"))
                    .totalRegisteredStudents(120L)
                    .totalRegisteredFaculty(25L)
                    .totalActiveFoodItems(18L)
                    .lowStockThreshold(lowStockThreshold != null ? lowStockThreshold : 10)
                    .lowStockFoodItemCount(3L)
                    .outOfStockFoodItemCount(1L)
                    .build();
        }

        @Override
        public StockAlertsDto getStockAlerts(Integer thresholdParam) {
            return StockAlertsDto.builder()
                    .threshold(thresholdParam != null ? thresholdParam : 10)
                    .totalActiveItems(18L)
                    .inStockCount(14L)
                    .lowStockCount(3L)
                    .outOfStockCount(1L)
                    .lowStockItems(List.of(FoodItemDto.builder().id(5L).foodName("Samosa").availableStock(4).build()))
                    .outOfStockItems(List.of(FoodItemDto.builder().id(6L).foodName("Cup Cake").availableStock(0).build()))
                    .stockOverview(List.of())
                    .recentAdjustments(List.of())
                    .build();
        }
    }

    private static class StubAdminUserService extends AdminUserService {
        public StubAdminUserService() {
            super(null, null);
        }

        @Override
        public UserDto createUser(AdminCreateUserRequest request) {
            return UserDto.builder()
                    .id(10L)
                    .registrationId(request.getRegistrationId().trim().toUpperCase())
                    .name(request.getFullName().trim())
                    .fullName(request.getFullName().trim())
                    .email(request.getEmail().trim().toLowerCase())
                    .phone(request.getPhone())
                    .department(request.getDepartment())
                    .role(request.getRole())
                    .active(true)
                    .build();
        }

        @Override
        public UserDto updateUser(Long userId, AdminUpdateUserRequest request) {
            return UserDto.builder()
                    .id(userId)
                    .registrationId("FAC1024")
                    .name(request.getFullName().trim())
                    .fullName(request.getFullName().trim())
                    .email(request.getEmail().trim().toLowerCase())
                    .phone(request.getPhone())
                    .department(request.getDepartment())
                    .role(request.getRole() != null ? request.getRole() : Role.FACULTY)
                    .active(true)
                    .build();
        }

        @Override
        public Page<UserDto> searchUsers(Role role, Boolean active, String search, Pageable pageable) {
            UserDto dto = UserDto.builder()
                    .id(1L)
                    .registrationId("23A91A0501")
                    .name("Sai Vardhan")
                    .fullName("Sai Vardhan")
                    .email("student@pragati.edu.in")
                    .role(Role.STUDENT)
                    .active(true)
                    .build();
            Pageable req = (pageable != null && pageable.isPaged()) ? pageable : PageRequest.of(0, 15);
            return new PageImpl<>(List.of(dto), req, 1);
        }

        @Override
        public UserDto getUserById(Long userId) {
            return UserDto.builder()
                    .id(userId)
                    .registrationId("FAC1024")
                    .name("Dr. S. Prasad")
                    .fullName("Dr. S. Prasad")
                    .email("faculty@pragati.edu.in")
                    .role(Role.FACULTY)
                    .active(true)
                    .build();
        }

        @Override
        public UserDto updateUserStatus(Long userId, boolean active) {
            UserDto dto = getUserById(userId);
            dto.setActive(active);
            return dto;
        }
    }

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        MappingJackson2HttpMessageConverter converter = new MappingJackson2HttpMessageConverter(mapper);

        dashboardMockMvc = MockMvcBuilders.standaloneSetup(new AdminDashboardController(new StubAdminDashboardService()))
                .setMessageConverters(converter)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        userMockMvc = MockMvcBuilders.standaloneSetup(new AdminUserController(new StubAdminUserService()))
                .setMessageConverters(converter)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/admin/dashboard/summary returns accurate operational and revenue metrics")
    void testGetDashboardSummary() throws Exception {
        dashboardMockMvc.perform(get("/api/admin/dashboard/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.totalOrdersToday").value(12))
                .andExpect(jsonPath("$.data.todaysSuccessfulRevenue").value(1840.50))
                .andExpect(jsonPath("$.data.lowStockFoodItemCount").value(3))
                .andExpect(jsonPath("$.data.timezone").value("Asia/Kolkata"));
    }

    @Test
    @DisplayName("GET /api/admin/dashboard/summary rejects negative threshold with 400 Bad Request")
    void testGetDashboardSummary_InvalidThreshold_Returns400() throws Exception {
        dashboardMockMvc.perform(get("/api/admin/dashboard/summary?lowStockThreshold=-2"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/admin/dashboard/stock-alerts returns low-stock and out-of-stock overview")
    void testGetStockAlerts() throws Exception {
        dashboardMockMvc.perform(get("/api/admin/dashboard/stock-alerts?threshold=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.lowStockCount").value(3))
                .andExpect(jsonPath("$.data.outOfStockCount").value(1))
                .andExpect(jsonPath("$.data.lowStockItems[0].foodName").value("Samosa"));
    }

    @Test
    @DisplayName("GET /api/admin/users returns filtered users without exposing passwords")
    void testListUsers() throws Exception {
        userMockMvc.perform(get("/api/admin/users?role=STUDENT&active=true&search=sai"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.content[0].registrationId").value("23A91A0501"))
                .andExpect(jsonPath("$.data.content[0].password").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/admin/users rejects invalid enum role or sort field with 400 Bad Request")
    void testListUsers_InvalidParams_Returns400() throws Exception {
        userMockMvc.perform(get("/api/admin/users?role=SUPERADMIN"))
                .andExpect(status().isBadRequest());

        userMockMvc.perform(get("/api/admin/users?sortBy=password"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("PATCH /api/admin/users/{id}/status toggles active status")
    void testUpdateUserStatus() throws Exception {
        UserStatusUpdateRequest req = new UserStatusUpdateRequest(false);

        userMockMvc.perform(patch("/api/admin/users/2/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.active").value(false));
    }

    @Test
    @DisplayName("POST /api/admin/users creates a new Student/Faculty account")
    void testCreateUserEndpoint() throws Exception {
        AdminCreateUserRequest req = AdminCreateUserRequest.builder()
                .fullName("Kiran Kumar")
                .registrationId("23A91A0599")
                .email("kiran@pragati.edu.in")
                .role(Role.STUDENT)
                .password("pass1234")
                .confirmPassword("pass1234")
                .build();

        userMockMvc.perform(post("/api/admin/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.registrationId").value("23A91A0599"))
                .andExpect(jsonPath("$.data.role").value("STUDENT"));
    }

    @Test
    @DisplayName("PUT /api/admin/users/{id} updates account details")
    void testUpdateUserEndpoint() throws Exception {
        AdminUpdateUserRequest req = AdminUpdateUserRequest.builder()
                .fullName("Dr. S. Prasad Updated")
                .email("prasad.updated@pragati.edu.in")
                .role(Role.FACULTY)
                .build();

        userMockMvc.perform(put("/api/admin/users/2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.fullName").value("Dr. S. Prasad Updated"));
    }

    @Test
    @DisplayName("All Admin controllers enforce hasRole('ADMIN') authorization")
    void testAdminControllersHaveAdminAuthorizationAnnotation() {
        PreAuthorize dashAuth = AdminDashboardController.class.getAnnotation(PreAuthorize.class);
        PreAuthorize userAuth = AdminUserController.class.getAnnotation(PreAuthorize.class);
        PreAuthorize orderAuth = AdminOrderController.class.getAnnotation(PreAuthorize.class);

        org.assertj.core.api.Assertions.assertThat(dashAuth).isNotNull();
        org.assertj.core.api.Assertions.assertThat(dashAuth.value()).isEqualTo("hasRole('ADMIN')");

        org.assertj.core.api.Assertions.assertThat(userAuth).isNotNull();
        org.assertj.core.api.Assertions.assertThat(userAuth.value()).isEqualTo("hasRole('ADMIN')");

        org.assertj.core.api.Assertions.assertThat(orderAuth).isNotNull();
        org.assertj.core.api.Assertions.assertThat(orderAuth.value()).isEqualTo("hasRole('ADMIN')");
    }
}
