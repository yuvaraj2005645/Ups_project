package com.fleetops.controller;

import com.fleetops.config.CorsConfig;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.Role;
import com.fleetops.model.Route;
import com.fleetops.model.RouteStatus;
import com.fleetops.model.User;
import com.fleetops.repository.ShipmentRepository;
import com.fleetops.repository.UserRepository;
import com.fleetops.security.JwtAuthFilter;
import com.fleetops.security.JwtUtil;
import com.fleetops.security.SecurityConfig;
import com.fleetops.security.UserDetailsServiceImpl;
import com.fleetops.service.AccountSecurityService;
import com.fleetops.service.AuthService;
import com.fleetops.service.DriverService;
import com.fleetops.service.RouteService;
import com.fleetops.service.ShipmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AuthController.class,
        RouteController.class,
        ShipmentController.class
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
class OnboardingAndWorkflowSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private ShipmentRepository shipmentRepository;
    @MockitoBean private AuthService authService;
    @MockitoBean private AccountSecurityService accountSecurityService;
    @MockitoBean private RouteService routeService;
    @MockitoBean private ShipmentService shipmentService;
    @MockitoBean private DriverService driverService;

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
    void authenticatedDispatcherCanPersistOnboardingCompletion() throws Exception {
        UserDTO dto = UserDTO.builder()
                .id("USR-002")
                .name("Dispatcher")
                .email("dispatcher@fleetops.com")
                .role(Role.DISPATCHER)
                .onboardingCompleted(true)
                .build();
        when(authService.updateOnboardingStatus("dispatcher@fleetops.com", true)).thenReturn(dto);

        mockMvc.perform(put("/api/auth/onboarding")
                        .header("Authorization", "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completed\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.onboardingCompleted").value(true));

        verify(authService).updateOnboardingStatus(eq("dispatcher@fleetops.com"), eq(true));
    }

    @Test
    void unauthenticatedOnboardingUpdateIsRejected() throws Exception {
        mockMvc.perform(put("/api/auth/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completed\":true}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void dispatcherCanAssignRouteWhileDriverIsForbiddenFromRouteAssignmentAndShipmentCreation() throws Exception {
        Route assignedRoute = Route.builder()
                .id("RT-99")
                .name("Morning Corridor")
                .status(RouteStatus.ACTIVE)
                .driverId("DR-1")
                .vehicleId("VH-1")
                .build();
        when(routeService.assign(any())).thenReturn(assignedRoute);

        mockMvc.perform(post("/api/routes/RT-99/assign")
                        .header("Authorization", "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"driverId\":\"DR-1\",\"vehicleId\":\"VH-1\",\"shipmentIds\":[\"SH-1\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value("RT-99"));

        mockMvc.perform(post("/api/routes/RT-99/assign")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"driverId\":\"DR-1\",\"vehicleId\":\"VH-1\",\"shipmentIds\":[\"SH-1\"]}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/shipments")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerName\":\"Test\",\"packageDescription\":\"Box\",\"weightKg\":10,\"volumeM3\":1,\"quantity\":1,\"pickupAddress\":\"A\",\"pickupLat\":13.0,\"pickupLng\":80.0,\"deliveryAddress\":\"B\",\"deliveryLat\":12.9,\"deliveryLng\":79.1,\"priority\":\"STANDARD\"}"))
                .andExpect(status().isForbidden());

        // Admin also retains onboarding access
        UserDTO adminDto = UserDTO.builder().id("USR-001").email("admin@fleetops.com").role(Role.ADMIN).onboardingCompleted(true).build();
        when(authService.updateOnboardingStatus("admin@fleetops.com", false)).thenReturn(adminDto);
        mockMvc.perform(put("/api/auth/onboarding")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"completed\":false}"))
                .andExpect(status().isOk());

        // Compatibility endpoint: dispatcher/admin allowed, driver forbidden
        when(routeService.evaluateCompatibility(any())).thenReturn(java.util.Collections.emptyList());
        mockMvc.perform(post("/api/routes/compatibility")
                        .header("Authorization", "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shipmentIds\":[\"SH-DEMO-52\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/routes/compatibility")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shipmentIds\":[\"SH-DEMO-52\"]}"))
                .andExpect(status().isForbidden());
    }
}
