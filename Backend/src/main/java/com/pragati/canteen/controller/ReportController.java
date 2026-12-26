package com.pragati.canteen.controller;

import com.pragati.canteen.dto.*;
import com.pragati.canteen.enums.OrderStatus;
import com.pragati.canteen.enums.PaymentStatus;
import com.pragati.canteen.service.ReportService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

/**
 * REST Controller for Admin Sales, Order, Food Popularity, Category,
 * and Inventory Reports, including RFC 4180 CSV Exports.
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/reports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class ReportController {

    private static final MediaType TEXT_CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final ReportService reportService;

    /**
     * Sales & Revenue report supporting Daily/Weekly/Monthly grouping and previous period comparison.
     */
    @GetMapping("/sales")
    public ResponseEntity<ApiResponse<SalesReportDto>> getSalesReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "DAILY") String groupBy,
            @RequestParam(required = false) PaymentStatus paymentStatus
    ) {
        SalesReportDto report = reportService.getSalesReport(startDate, endDate, groupBy, paymentStatus);
        return ResponseEntity.ok(ApiResponse.success("Sales report generated successfully.", report));
    }

    /**
     * Order breakdown report keeping OrderStatus and PaymentStatus independent.
     */
    @GetMapping("/orders")
    public ResponseEntity<ApiResponse<OrderReportDto>> getOrderReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) OrderStatus orderStatus,
            @RequestParam(required = false) PaymentStatus paymentStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(defaultValue = "orderDate") String sortBy,
            @RequestParam(defaultValue = "desc") String direction
    ) {
        OrderReportDto report = reportService.getOrderReport(
                startDate, endDate, orderStatus, paymentStatus, page, size, sortBy, direction
        );
        return ResponseEntity.ok(ApiResponse.success("Order report generated successfully.", report));
    }

    /**
     * Popular food items ranking using immutable order-time snapshots.
     */
    @GetMapping("/popular-foods")
    public ResponseEntity<ApiResponse<PopularFoodReportDto>> getPopularFoodsReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "quantity") String sortBy,
            @RequestParam(defaultValue = "20") int limit
    ) {
        PopularFoodReportDto report = reportService.getPopularFoodsReport(startDate, endDate, sortBy, limit);
        return ResponseEntity.ok(ApiResponse.success("Popular food items report generated successfully.", report));
    }

    /**
     * Category performance & sales contribution breakdown.
     */
    @GetMapping("/category-performance")
    public ResponseEntity<ApiResponse<CategoryPerformanceReportDto>> getCategoryPerformanceReport(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        CategoryPerformanceReportDto report = reportService.getCategoryPerformanceReport(startDate, endDate);
        return ResponseEntity.ok(ApiResponse.success("Category performance report generated successfully.", report));
    }

    /**
     * Active food items inventory health, low-stock alerts, and stock audit overview.
     */
    @GetMapping("/inventory")
    public ResponseEntity<ApiResponse<InventoryReportDto>> getInventoryReport(
            @RequestParam(defaultValue = "10") int threshold
    ) {
        InventoryReportDto report = reportService.getInventoryReport(threshold);
        return ResponseEntity.ok(ApiResponse.success("Inventory report generated successfully.", report));
    }

    // =========================================================================
    // CSV Export Endpoints
    // =========================================================================

    @GetMapping(value = "/sales/export", produces = "text/csv")
    public ResponseEntity<byte[]> exportSalesCsv(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "DAILY") String groupBy,
            @RequestParam(required = false) PaymentStatus paymentStatus
    ) {
        String csv = reportService.exportSalesReportCsv(startDate, endDate, groupBy, paymentStatus);
        return buildCsvDownload("sales-report.csv", csv);
    }

    @GetMapping(value = "/orders/export", produces = "text/csv")
    public ResponseEntity<byte[]> exportOrdersCsv(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(required = false) OrderStatus orderStatus,
            @RequestParam(required = false) PaymentStatus paymentStatus
    ) {
        String csv = reportService.exportOrderReportCsv(startDate, endDate, orderStatus, paymentStatus);
        return buildCsvDownload("orders-report.csv", csv);
    }

    @GetMapping(value = "/popular-foods/export", produces = "text/csv")
    public ResponseEntity<byte[]> exportPopularFoodsCsv(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "quantity") String sortBy,
            @RequestParam(defaultValue = "50") int limit
    ) {
        String csv = reportService.exportPopularFoodsCsv(startDate, endDate, sortBy, limit);
        return buildCsvDownload("popular-foods-report.csv", csv);
    }

    @GetMapping(value = "/inventory/export", produces = "text/csv")
    public ResponseEntity<byte[]> exportInventoryCsv(
            @RequestParam(defaultValue = "10") int threshold
    ) {
        String csv = reportService.exportInventoryReportCsv(threshold);
        return buildCsvDownload("inventory-report.csv", csv);
    }

    private ResponseEntity<byte[]> buildCsvDownload(String filename, String content) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(TEXT_CSV)
                .body(content.getBytes(StandardCharsets.UTF_8));
    }
}
