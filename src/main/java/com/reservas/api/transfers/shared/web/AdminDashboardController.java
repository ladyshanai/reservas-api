package com.reservas.api.transfers.shared.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.reservas.api.transfers.shared.service.DashboardService;
import com.reservas.api.transfers.shared.web.dto.DashboardResponse;

/** Admin only: protected by the /api/v1/admin/** rule in SecurityConfig. */
@RestController
public class AdminDashboardController {

    private final DashboardService dashboard;

    public AdminDashboardController(DashboardService dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping("/api/v1/admin/dashboard")
    public DashboardResponse summary() {
        return dashboard.summary();
    }
}
