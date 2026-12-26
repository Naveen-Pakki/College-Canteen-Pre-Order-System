package com.pragati.canteen.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.pragati.canteen.dto.*;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import com.pragati.canteen.enums.ReportGrouping;
import com.pragati.canteen.exception.GlobalExceptionHandler;
import com.pragati.canteen.exception.InvalidOperationException;
import com.pragati.canteen.service.ReportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@DisplayName("Module 8 - ReportController REST API & CSV Export Tests")
class ReportControllerTest {

    private MockMvc mockMvc;

    private static class StubReportService extends ReportService {
        public StubReportService() {
            super(null, null, null, null, null, null);
        }

        @Override
        public SalesReportDto getSalesReport(LocalDate startDate, LocalDate endDate, String groupBy, PaymentStatus ps) {
            if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
                throw new InvalidOperationException("Invalid date range: startDate cannot be after endDate.");
            }
            ReportGrouping grouping = ReportGrouping.fromValue(groupBy);
            return SalesReportDto.builder()
                    .startDate(startDate != null ? startDate : LocalDate.now().minusDays(29))
                    .endDate(endDate != null ? endDate : LocalDate.now())
                    .timezone("Asia/Kolkata")
                    .groupBy(grouping)
                    .totalSuccessfulRevenue(new BigDecimal("2500.00"))
                    .totalCapturedPayments(20L)
                    .totalOrders(25L)
                    .paidOrdersCount(20L)
                    .averageOrderValue(new BigDecimal("125.00"))
                    .groupedRevenue(List.of(
                            SalesReportDto.SalesPeriodDto.builder()
                                    .periodLabel("2026-W50")
                                    .periodStart(LocalDate.of(2026, 12, 7))
                                    .periodEnd(LocalDate.of(2026, 12, 13))
                                    .revenue(new BigDecimal("2500.00"))
                                    .capturedPaymentCount(20L)
                                    .orderCount(25L)
                                    .build()
                    ))
                    .build();
        }

        @Override
        public OrderReportDto getOrderReport(LocalDate s, LocalDate e, OrderStatus os, PaymentStatus ps, int page, int size, String sortBy, String dir) {
            return OrderReportDto.builder()
                    .startDate(LocalDate.now().minusDays(29))
                    .endDate(LocalDate.now())
                    .timezone("Asia/Kolkata")
                    .totalOrders(25L)
                    .completedOrders(18L)
                    .cancelledOrders(2L)
                    .paymentFailedCount(1L)
                    .averageOrderValue(new BigDecimal("125.00"))
                    .ordersByOrderStatus(Map.of(OrderStatus.COMPLETED, 18L))
                    .ordersByPaymentStatus(Map.of(PaymentStatus.SUCCESS, 20L))
                    .dailyOrderCounts(List.of())
                    .orders(new PageImpl<>(List.of(), PageRequest.of(page, size), 0))
                    .build();
        }

        @Override
        public PopularFoodReportDto getPopularFoodsReport(LocalDate s, LocalDate e, String sortBy, int limit) {
            return PopularFoodReportDto.builder()
                    .sortedBy(sortBy)
                    .limit(limit)
                    .totalUnitsSold(50L)
                    .totalSalesRevenue(new BigDecimal("2500.00"))
                    .items(List.of(PopularFoodReportDto.PopularFoodItemStat.builder()
                            .rank(1)
                            .foodName("Masala Dosa")
                            .categoryName("Breakfast")
                            .totalQuantitySold(50L)
                            .totalSalesAmount(new BigDecimal("2500.00"))
                            .orderCount(20L)
                            .averageUnitPrice(new BigDecimal("50.00"))
                            .build()))
                    .build();
        }

        @Override
        public CategoryPerformanceReportDto getCategoryPerformanceReport(LocalDate s, LocalDate e) {
            return CategoryPerformanceReportDto.builder()
                    .totalQuantitySold(50L)
                    .totalSalesAmount(new BigDecimal("2500.00"))
                    .categories(List.of(CategoryPerformanceReportDto.CategoryStat.builder()
                            .categoryName("Breakfast")
                            .quantitySold(50L)
                            .successfulSalesAmount(new BigDecimal("2500.00"))
                            .orderCount(20L)
                            .percentageContribution(new BigDecimal("100.00"))
                            .build()))
                    .build();
        }

        @Override
        public InventoryReportDto getInventoryReport(int threshold) {
            return InventoryReportDto.builder()
                    .lowStockThreshold(threshold)
                    .totalActiveItems(16L)
                    .inStockCount(14L)
                    .lowStockCount(2L)
                    .outOfStockCount(0L)
                    .build();
        }

        @Override
        public String exportSalesReportCsv(LocalDate s, LocalDate e, String groupBy, PaymentStatus ps) {
            return "Period,Period Start,Period End,Successful Revenue (INR),Captured Payments,Total Orders\r\n2026-12-09,2026-12-09,2026-12-09,2500.00,20,25\r\n";
        }

        @Override
        public String exportOrderReportCsv(LocalDate s, LocalDate e, OrderStatus os, PaymentStatus ps) {
            return "Order Number,Pickup Token\r\nPU-2026-000001,TKT-01\r\n";
        }

        @Override
        public String exportPopularFoodsCsv(LocalDate s, LocalDate e, String sortBy, int limit) {
            return "Rank,Food Item Name\r\n1,Masala Dosa\r\n";
        }

        @Override
        public String exportInventoryReportCsv(int threshold) {
            return "Food ID,Food Name,Stock Status\r\n1,Masala Dosa,IN_STOCK\r\n";
        }
    }

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);

        mockMvc = MockMvcBuilders.standaloneSetup(new ReportController(new StubReportService()))
                .setMessageConverters(new ByteArrayHttpMessageConverter(), new MappingJackson2HttpMessageConverter(mapper))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/admin/reports/sales returns grouped sales analytics")
    void testGetSalesReport() throws Exception {
        mockMvc.perform(get("/api/admin/reports/sales?groupBy=WEEKLY&startDate=2026-12-01&endDate=2026-12-09"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.groupBy").value("WEEKLY"))
                .andExpect(jsonPath("$.data.totalSuccessfulRevenue").value(2500.00));
    }

    @Test
    @DisplayName("GET /api/admin/reports/sales rejects invalid dates and invalid grouping with 400")
    void testGetSalesReport_Validation_Returns400() throws Exception {
        mockMvc.perform(get("/api/admin/reports/sales?startDate=2026-12-10&endDate=2026-12-01"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/admin/reports/sales?groupBy=INVALID_GROUP"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("GET /api/admin/reports/orders returns status and payment breakdowns")
    void testGetOrderReport() throws Exception {
        mockMvc.perform(get("/api/admin/reports/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.totalOrders").value(25))
                .andExpect(jsonPath("$.data.completedOrders").value(18));
    }

    @Test
    @DisplayName("GET /api/admin/reports/popular-foods and /category-performance and /inventory return expected payloads")
    void testPopularFoodsCategoryAndInventoryReports() throws Exception {
        mockMvc.perform(get("/api/admin/reports/popular-foods?sortBy=quantity"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].foodName").value("Masala Dosa"));

        mockMvc.perform(get("/api/admin/reports/category-performance"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.categories[0].percentageContribution").value(100.00));

        mockMvc.perform(get("/api/admin/reports/inventory?threshold=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalActiveItems").value(16));
    }

    @Test
    @DisplayName("CSV export endpoints return text/csv attachments cleanly")
    void testCsvExportEndpoints() throws Exception {
        mockMvc.perform(get("/api/admin/reports/sales/export"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("sales-report.csv")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(containsString("2500.00")));

        mockMvc.perform(get("/api/admin/reports/orders/export"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("orders-report.csv")));

        mockMvc.perform(get("/api/admin/reports/popular-foods/export"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("popular-foods-report.csv")));

        mockMvc.perform(get("/api/admin/reports/inventory/export"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("inventory-report.csv")));
    }

    @Test
    @DisplayName("ReportController strictly requires ADMIN authority")
    void testReportControllerHasPreAuthorizeAdmin() {
        PreAuthorize annotation = ReportController.class.getAnnotation(PreAuthorize.class);
        assertThat(annotation).isNotNull();
        assertThat(annotation.value()).isEqualTo("hasRole('ADMIN')");
    }
}
