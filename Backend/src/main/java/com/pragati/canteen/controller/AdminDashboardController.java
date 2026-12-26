package com.pragati.canteen.controller;

import com.pragati.canteen.dto.AdminDashboardSummaryDto;
import com.pragati.canteen.dto.ApiResponse;
import com.pragati.canteen.dto.StockAlertsDto;
import com.pragati.canteen.service.AdminDashboardService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * REST Controller for Canteen Admin Dashboard operational & revenue metrics
 * and low-stock alerts.
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminDashboardController {

    private final AdminDashboardService adminDashboardService;

    /**
     * Retrieves aggregated daily order counts, revenue from captured payments,
     * registered user metrics, and active/low-stock inventory counts.
     */
    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<AdminDashboardSummaryDto>> getDashboardSummary(
            @RequestParam(defaultValue = "10") int lowStockThreshold
    ) {
        AdminDashboardSummaryDto summary = adminDashboardService.getDashboardSummary(lowStockThreshold);
        return ResponseEntity.ok(ApiResponse.success("Admin dashboard summary retrieved successfully.", summary));
    }

    /**
     * Retrieves low-stock, out-of-stock, overall stock overview, and recent stock adjustment audits.
     */
    @GetMapping("/stock-alerts")
    public ResponseEntity<ApiResponse<StockAlertsDto>> getStockAlerts(
            @RequestParam(defaultValue = "10") int threshold
    ) {
        StockAlertsDto alerts = adminDashboardService.getStockAlerts(threshold);
        return ResponseEntity.ok(ApiResponse.success("Inventory stock alerts retrieved successfully.", alerts));
    }
}
