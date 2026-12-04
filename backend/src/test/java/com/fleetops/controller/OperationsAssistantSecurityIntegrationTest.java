package com.fleetops.controller;

import com.fleetops.ai.AiClient;
import com.fleetops.config.CorsConfig;
import com.fleetops.exception.AiProviderException;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import com.fleetops.security.JwtAuthFilter;
import com.fleetops.security.JwtUtil;
import com.fleetops.security.SecurityConfig;
import com.fleetops.security.UserDetailsServiceImpl;
import com.fleetops.service.AdminAiService;
import com.fleetops.service.DispatcherAiService;
import com.fleetops.service.DriverAiService;
import com.fleetops.service.DriverService;
import com.fleetops.service.NotificationService;
import com.fleetops.service.OperationsAssistantService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        OperationsAssistantController.class,
        AdminAiController.class,
        DispatcherAiController.class,
        DriverAiController.class
})
@Import({
        SecurityConfig.class,
        JwtAuthFilter.class,
        JwtUtil.class,
        UserDetailsServiceImpl.class,
        GlobalExceptionHandler.class,
        CorsConfig.class,
        OperationsAssistantService.class
})
@TestPropertySource(properties = {
        "fleetops.jwt.secret=TestOnlyStrongSecretKeyForFleetOpsIntegrationSuite2026With64CharsMinimum!",
        "fleetops.jwt.expiration=3600000"
})
public class OperationsAssistantSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private ShipmentRepository shipmentRepository;
    @MockitoBean private VehicleRepository vehicleRepository;
    @MockitoBean private DriverRepository driverRepository;
    @MockitoBean private RouteRepository routeRepository;
    @MockitoBean private DeliveryRepository deliveryRepository;
    @MockitoBean private NotificationService notificationService;
    @MockitoBean private DriverService driverService;
    @MockitoBean private AiClient aiClient;
    @MockitoBean private AdminAiService adminAiService;
    @MockitoBean private DispatcherAiService dispatcherAiService;
    @MockitoBean private DriverAiService driverAiService;

    private String adminToken;
    private String dispatcherToken;
    private String driverToken;

    @BeforeEach
    void setUp() {
        User admin = User.builder()
                .id("USR-001").name("Admin").email("admin@fleetops.com")
                .password("$2a$10$encoded").role(Role.ADMIN).active(true).build();
        User dispatcher = User.builder()
                .id("USR-002").name("Priya").email("dispatcher@fleetops.com")
                .password("$2a$10$encoded").role(Role.DISPATCHER).active(true).build();
        User driver = User.builder()
                .id("USR-003").name("Ravi").email("driver@fleetops.com")
                .password("$2a$10$encoded").role(Role.DRIVER).active(true).build();

        Driver d01 = Driver.builder().id("D-01").name("Ravi").email("driver@fleetops.com").userId("USR-003").build();

        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(admin));
        when(userRepository.findByEmailIgnoreCase("dispatcher@fleetops.com")).thenReturn(Optional.of(dispatcher));
        when(userRepository.findByEmailIgnoreCase("driver@fleetops.com")).thenReturn(Optional.of(driver));
        when(driverService.findByEmail("driver@fleetops.com")).thenReturn(d01);

        adminToken = jwtUtil.generateToken(admin);
        dispatcherToken = jwtUtil.generateToken(dispatcher);
        driverToken = jwtUtil.generateToken(driver);

        Vehicle maint = Vehicle.builder()
                .id("VH-002").registrationNumber("TN02BB2222")
                .type(VehicleType.PICKUP_TRUCK).status(VehicleStatus.UNDER_MAINTENANCE).build();
        Shipment delayed = Shipment.builder()
                .id("SH-101").customerName("Apex").deliveryAddress("Chennai")
                .status(ShipmentStatus.DELAYED).priority(ShipmentPriority.URGENT).build();
        Route routeD01 = Route.builder()
                .id("RT-001").name("D-01 Route").driverId("D-01").status(RouteStatus.ACTIVE).build();
        Route routeD02 = Route.builder()
                .id("RT-002").name("D-02 Route").driverId("D-02").status(RouteStatus.ACTIVE).build();

        when(vehicleRepository.findAll()).thenReturn(List.of(maint));
        when(shipmentRepository.findAll()).thenReturn(List.of(delayed));
        when(driverRepository.findAll()).thenReturn(List.of(d01));
        when(routeRepository.findAll()).thenReturn(List.of(routeD01, routeD02));
        when(deliveryRepository.findAll()).thenReturn(Collections.emptyList());
        when(routeRepository.findByDriverId("D-01")).thenReturn(List.of(routeD01));
        when(routeRepository.findById("RT-002")).thenReturn(Optional.of(routeD02));
    }

    @Test
    @DisplayName("TEST 1 & 9: Admin JWT authenticates and queries /api/ai/assistant/query successfully")
    void adminCanQueryAssistant() throws Exception {
        mockMvc.perform(post("/api/ai/assistant/query")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Which vehicles are currently unavailable?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.authorizedRole").value("ADMIN"))
                .andExpect(jsonPath("$.data.supportingRecordsCount").value(1));
    }

    @Test
    @DisplayName("TEST 3 & 9: Dispatcher JWT queries /api/ai/assistant/query and is denied /api/ai/admin/query")
    void dispatcherScopeAndRoleEnforcement() throws Exception {
        mockMvc.perform(post("/api/ai/assistant/query")
                        .header("Authorization", "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Which shipments are delayed?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.authorizedRole").value("DISPATCHER"))
                .andExpect(jsonPath("$.data.supportingRecordsCount").value(1));

        // Dispatcher calling strictly Admin endpoint must still get 403 Access Denied
        mockMvc.perform(post("/api/ai/admin/query")
                        .header("Authorization", "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Which vehicles are currently unavailable?\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("TEST 4 & 5: Driver D-01 accesses own routes and is denied other driver's route")
    void driverScopeAndCrossDriverDenial() throws Exception {
        mockMvc.perform(post("/api/ai/assistant/query")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Which routes are assigned to me?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.authorizedRole").value("DRIVER"))
                .andExpect(jsonPath("$.data.supportingRecordsCount").value(1));

        mockMvc.perform(post("/api/ai/assistant/query")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Show routes for D-02\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(post("/api/ai/dispatcher/query")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Which shipments are delayed?\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("TEST 6: Missing or invalid JWT returns 401 Unauthorized")
    void unauthenticatedAndInvalidTokenReturns401() throws Exception {
        mockMvc.perform(post("/api/ai/assistant/query")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Which vehicles are currently unavailable?\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(post("/api/ai/assistant/query")
                        .header("Authorization", "Bearer invalid.jwt.token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Which vehicles are currently unavailable?\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("TEST 8: AI provider failure returns 503 Service Unavailable with clean error message")
    void aiProviderFailureReturns503() throws Exception {
        when(aiClient.isAvailable()).thenReturn(true);
        when(aiClient.promptStrict(anyString(), anyString()))
                .thenThrow(new AiProviderException("The external AI provider is temporarily unavailable or timed out. Please retry."));

        mockMvc.perform(post("/api/ai/assistant/query")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"query\":\"Summarize strategic risks for next quarter\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("The external AI provider is temporarily unavailable or timed out. Please retry."));
    }
}
