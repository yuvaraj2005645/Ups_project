package com.fleetops.service;

import com.fleetops.ai.GeminiAiClient;
import com.fleetops.config.CorsConfig;
import com.fleetops.controller.DashboardController;
import com.fleetops.dto.DashboardOverviewResponse;
import com.fleetops.dto.RouteReportResponse;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import com.fleetops.security.JwtAuthFilter;
import com.fleetops.security.JwtUtil;
import com.fleetops.security.SecurityConfig;
import com.fleetops.security.UserDetailsServiceImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuditRegressionUnitTest {

    @Mock private ShipmentRepository shipmentRepository;
    @Mock private VehicleRepository vehicleRepository;
    @Mock private RouteRepository routeRepository;
    @Mock private DriverRepository driverRepository;
    @Mock private DeliveryRepository deliveryRepository;

    @InjectMocks
    private ReportService reportService;

    @Test
    @DisplayName("ReportService returns 0.0 avgOptimizationImprovement when no optimized routes exist (never fake 12.5%)")
    void routeReportDoesNotFabricateImprovementPercentage() {
        when(routeRepository.findAll()).thenReturn(List.of(
                Route.builder().id("RT-1").name("Plain Route").status(RouteStatus.PLANNED).optimized(false).totalDistanceKm(50).build()
        ));

        RouteReportResponse res = reportService.getRouteReport();
        assertEquals(0.0, res.getAvgOptimizationImprovement());
    }

    @Test
    @DisplayName("GeminiAiClient fails closed without leaking secret URL or throwing NPE when unavailable")
    void geminiClientHandlesUnavailableSafely() {
        GeminiAiClient client = new GeminiAiClient(false, "", "gemini-2.5-flash", 5000, new ObjectMapper());
        assertFalse(client.isAvailable());
        assertTrue(client.prompt("sys", "user").isEmpty());
    }
}

@WebMvcTest(controllers = DashboardController.class)
@Import({
        SecurityConfig.class,
        JwtAuthFilter.class,
        JwtUtil.class,
        UserDetailsServiceImpl.class,
        GlobalExceptionHandler.class,
        CorsConfig.class
})
@TestPropertySource(properties = {
        "fleetops.jwt.secret=TestOnlyStrongSecretKeyForFleetOpsIntegrationSuite2026With64CharsMinimum!",
        "fleetops.jwt.expiration=3600000"
})
class DashboardSuperAdminRoleRecognitionTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private ShipmentRepository shipmentRepository;
    @MockitoBean private DashboardService dashboardService;
    @MockitoBean private DashboardEventService dashboardEventService;

    @Test
    void superAdminRecognizedAsAdminForPendingApprovalsOnDashboardOverview() throws Exception {
        User superAdmin = User.builder()
                .id("USR-SA")
                .name("Super Admin")
                .email("superadmin@fleetops.com")
                .password("x")
                .role(Role.SUPER_ADMIN)
                .active(true)
                .build();
        when(userRepository.findByEmailIgnoreCase("superadmin@fleetops.com")).thenReturn(Optional.of(superAdmin));
        when(dashboardService.getOverview(eq(null), eq(true))).thenReturn(DashboardOverviewResponse.builder().build());

        String token = jwtUtil.generateToken(superAdmin);

        mockMvc.perform(get("/api/dashboard/overview").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        verify(dashboardService).getOverview(eq(null), eq(true));
    }
}
