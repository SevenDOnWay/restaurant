package org.example.backend.dashboard.controller;

import org.example.backend.dashboard.dto.BestSellerDto;
import org.example.backend.dashboard.dto.DailyRevenueDto;
import org.example.backend.dashboard.dto.MenuItemRatingDto;
import org.example.backend.dashboard.service.DashboardService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Dashboard", description = "Sales reports. ADMIN, MANAGER.")
@RestController
@RequestMapping("/api/dashboard")
@CrossOrigin(origins = "*")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Operation(summary = "Daily revenue", description = "Revenue per day for the last `days` days (default 7).")
    @GetMapping("/revenue")
    public ResponseEntity<List<DailyRevenueDto>> getRevenueData(
            @RequestParam(name = "days", defaultValue = "7") int days
    ) {
        return ResponseEntity.ok(dashboardService.getRevenueData(days));
    }

    @Operation(summary = "Best sellers", description = "Top dishes by quantity sold (default 5).")
    @GetMapping("/bestsellers")
    public ResponseEntity<List<BestSellerDto>> getBestSellers(
            @RequestParam(name = "limit", defaultValue = "5") int limit
    ) {
        return ResponseEntity.ok(dashboardService.getBestSellers(limit));
    }

    @Operation(summary = "Dish ratings", description = "Average review rating per dish.")
    @GetMapping("/ratings")
    public ResponseEntity<List<MenuItemRatingDto>> getMenuItemRatings() {
        return ResponseEntity.ok(dashboardService.getMenuItemRatings());
    }
}
