package org.example.backend.controller;

import org.example.backend.dto.BestSellerDto;
import org.example.backend.dto.DailyRevenueDto;
import org.example.backend.dto.MenuItemRatingDto;
import org.example.backend.service.DashboardService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/dashboard")
@CrossOrigin(origins = "*")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/revenue")
    public ResponseEntity<List<DailyRevenueDto>> getRevenueData(
            @RequestParam(name = "days", defaultValue = "7") int days
    ) {
        return ResponseEntity.ok(dashboardService.getRevenueData(days));
    }

    @GetMapping("/bestsellers")
    public ResponseEntity<List<BestSellerDto>> getBestSellers(
            @RequestParam(name = "limit", defaultValue = "5") int limit
    ) {
        return ResponseEntity.ok(dashboardService.getBestSellers(limit));
    }

    @GetMapping("/ratings")
    public ResponseEntity<List<MenuItemRatingDto>> getMenuItemRatings() {
        return ResponseEntity.ok(dashboardService.getMenuItemRatings());
    }
}
