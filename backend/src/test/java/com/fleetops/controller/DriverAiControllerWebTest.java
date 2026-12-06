package com.fleetops.controller;

import com.fleetops.config.CorsConfig;
import com.fleetops.dto.ai.DriverDayPlanResponse;
import com.fleetops.dto.ai.ExceptionAssistantDtos;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.*;
import com.fleetops.repository.UserRepository;
import com.fleetops.security.JwtAuthFilter;
import com.fleetops.security.JwtUtil;
import com.fleetops.security.SecurityConfig;
import com.fleetops.security.UserDetailsServiceImpl;
import com.fleetops.service.DriverAiService;
import com.fleetops.service.OperationsAssistantService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = DriverAiController.class)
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
class DriverAiControllerWebTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private DriverAiService driverAiService;
    @MockitoBean private OperationsAssistantService operationsAssistantService;

    private String driverToken;

    @BeforeEach
    void setUp() {
        User drv = User.builder()
                .id("USR-DRV-1")
                .name("Driver User")
                .email("driver@fleetops.com")
                .password("x")
                .role(Role.DRIVER)
                .active(true)
                .build();
        when(userRepository.findByEmailIgnoreCase("driver@fleetops.com")).thenReturn(Optional.of(drv));
        driverToken = jwtUtil.generateToken(drv);
    }

    @Test
    void rejectsUnauthenticatedDriverAiRequests() throws Exception {
        mockMvc.perform(get("/api/ai/driver/day-plan"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/ai/driver/exceptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shipmentId\":\"SH-DEMO-44\",\"issueType\":\"BLOCKED_ROAD\",\"driverDescription\":\"Road closed\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void returns403WhenDriverReportsExceptionOnAnotherDriversShipment() throws Exception {
        when(driverAiService.reportException(any(), eq("driver@fleetops.com")))
                .thenThrow(new AccessDeniedException("You are not assigned to shipment SH-DEMO-99"));

        mockMvc.perform(post("/api/ai/driver/exceptions")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shipmentId\":\"SH-DEMO-99\",\"issueType\":\"BLOCKED_ROAD\",\"driverDescription\":\"Road closed\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void returnsDayPlanAndLogsExceptionForAuthenticatedDriver() throws Exception {
        DriverDayPlanResponse plan = DriverDayPlanResponse.builder()
                .driverId("DR-001")
                .driverName("Driver User")
                .totalStops(2)
                .build();
        when(driverAiService.getDayPlan("driver@fleetops.com", null)).thenReturn(plan);

        mockMvc.perform(get("/api/ai/driver/day-plan")
                        .header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.driverId").value("DR-001"))
                .andExpect(jsonPath("$.data.totalStops").value(2));

        ExceptionAssistantDtos.ReportResponse reportResponse = ExceptionAssistantDtos.ReportResponse.builder()
                .shipmentId("SH-DEMO-34")
                .issueType("BLOCKED_ROAD")
                .dispatcherNotified(true)
                .build();
        when(driverAiService.reportException(any(), eq("driver@fleetops.com"))).thenReturn(reportResponse);

        mockMvc.perform(post("/api/ai/driver/exceptions")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shipmentId\":\"SH-DEMO-34\",\"issueType\":\"BLOCKED_ROAD\",\"driverDescription\":\"Blocked street\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shipmentId").value("SH-DEMO-34"))
                .andExpect(jsonPath("$.data.dispatcherNotified").value(true));
    }
}
