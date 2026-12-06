package com.fleetops.controller;

import com.fleetops.config.CorsConfig;
import com.fleetops.dto.ChartAnalyticsResponse;
import com.fleetops.dto.DashboardOverviewResponse;
import com.fleetops.dto.ShipmentReportResponse;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.*;
import com.fleetops.repository.ShipmentRepository;
import com.fleetops.repository.UserRepository;
import com.fleetops.security.JwtAuthFilter;
import com.fleetops.security.JwtUtil;
import com.fleetops.security.SecurityConfig;
import com.fleetops.security.UserDetailsServiceImpl;
import com.fleetops.service.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        DashboardController.class,
        ReportController.class,
        UserController.class,
        WarehouseController.class,
        VehicleController.class
})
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
class BackendSecurityAndEndpointsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private ShipmentRepository shipmentRepository;
    @MockitoBean private DashboardService dashboardService;
    @MockitoBean private ReportService reportService;
    @MockitoBean private UserService userService;
    @MockitoBean private WarehouseService warehouseService;
    @MockitoBean private VehicleService vehicleService;

    private String adminToken;
    private String dispatcherToken;
    private String driverToken;

    @BeforeEach
    void setUp() {
        User admin = User.builder().id("USR-001").name("Admin").email("admin@fleetops.com").password("x").role(Role.ADMIN).active(true).build();
        User disp = User.builder().id("USR-002").name("Dispatcher").email("dispatcher@fleetops.com").password("x").role(Role.DISPATCHER).active(true).build();
        User drv = User.builder().id("USR-003").name("Driver").email("driver@fleetops.com").password("x").role(Role.DRIVER).active(true).build();

        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(admin));
        when(userRepository.findByEmailIgnoreCase("dispatcher@fleetops.com")).thenReturn(Optional.of(disp));
        when(userRepository.findByEmailIgnoreCase("driver@fleetops.com")).thenReturn(Optional.of(drv));

        adminToken = jwtUtil.generateToken(admin);
        dispatcherToken = jwtUtil.generateToken(disp);
        driverToken = jwtUtil.generateToken(drv);
    }

    @Test
    void driverBlockedFromAdminDashboardReportsAndUsers() throws Exception {
        mockMvc.perform(get("/api/dashboard/overview").header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/reports/shipments").header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/users/USR-001").header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void dispatcherCanExportReportsAndQueryWarehouseShipments() throws Exception {
        when(dashboardService.getOverview(null, false)).thenReturn(DashboardOverviewResponse.builder().totalShipments(5).build());
        when(reportService.exportShipmentsCsv(null, null)).thenReturn("ID,Customer\nSH-1,Acme\n");
        when(warehouseService.getById("WH-01")).thenReturn(Warehouse.builder().id("WH-01").name("Hub").build());
        when(shipmentRepository.findByWarehouseId("WH-01")).thenReturn(List.of(Shipment.builder().id("SH-1").warehouseId("WH-01").build()));

        mockMvc.perform(get("/api/dashboard/overview").header("Authorization", "Bearer " + dispatcherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalShipments").value(5));

        mockMvc.perform(get("/api/reports/shipments/export").header("Authorization", "Bearer " + dispatcherToken))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/csv;charset=UTF-8"));

        mockMvc.perform(get("/api/warehouses/WH-01/shipments").header("Authorization", "Bearer " + dispatcherToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value("SH-1"));
    }

    @Test
    void invalidEnumAndMalformedJsonReturn400InsteadOf500() throws Exception {
        mockMvc.perform(patch("/api/vehicles/VH-1/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"INVALID_STATUS\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(patch("/api/vehicles/VH-1/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad-json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void chartAnalyticsEnforcesRoleAccessAndAllowsAdmin() throws Exception {
        when(dashboardService.getChartAnalytics("vehicle-utilization", "all", null, null, null, null, null, null, null))
                .thenReturn(ChartAnalyticsResponse.builder()
                        .chartId("vehicle-utilization")
                        .dateFilterSupported(false)
                        .seriesData(List.of(java.util.Map.of("regNumber", "TN01AA1000", "utilization", 65.0)))
                        .build());

        mockMvc.perform(get("/api/dashboard/analytics/vehicle-utilization")
                        .header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/dashboard/analytics/vehicle-utilization")
                        .param("range", "all")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.chartId").value("vehicle-utilization"))
                .andExpect(jsonPath("$.data.seriesData[0].regNumber").value("TN01AA1000"));
    }
}
