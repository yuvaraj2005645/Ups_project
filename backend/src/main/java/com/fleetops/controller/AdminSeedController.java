package com.fleetops.controller;

import com.fleetops.dto.ApiResponse;
import com.fleetops.service.DashboardEventService;
import com.fleetops.service.DemoDataSeedService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminSeedController {

    private final DemoDataSeedService demoDataSeedService;

    @Autowired(required = false)
    private DashboardEventService dashboardEventService;

    @PostMapping("/seed-demo")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> triggerDemoSeed() {
        Map<String, Object> summary = demoDataSeedService.seedDemoData();
        if (dashboardEventService != null) {
            dashboardEventService.publish("DEMO_DATA_SEEDED", "ADMIN");
        }
        return ResponseEntity.ok(ApiResponse.ok("Demonstration dataset verified and seeded.", summary));
    }
}
