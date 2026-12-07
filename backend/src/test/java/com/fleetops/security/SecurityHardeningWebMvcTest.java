package com.fleetops.security;

import com.fleetops.config.CorsConfig;
import com.fleetops.controller.AuthController;
import com.fleetops.controller.DispatcherAiController;
import com.fleetops.controller.DriverPortalController;
import com.fleetops.controller.NotificationController;
import com.fleetops.controller.VehicleController;
import com.fleetops.controller.WarehouseController;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.Role;
import com.fleetops.model.User;
import com.fleetops.model.UserApprovalStatus;
import com.fleetops.repository.ShipmentRepository;
import com.fleetops.repository.UserRepository;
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

import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        AuthController.class,
        NotificationController.class,
        WarehouseController.class,
        VehicleController.class,
        DriverPortalController.class,
        DispatcherAiController.class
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
class SecurityHardeningWebMvcTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private AuthService authService;
    @MockitoBean private AccountSecurityService accountSecurityService;
    @MockitoBean private NotificationService notificationService;
    @MockitoBean private WarehouseService warehouseService;
    @MockitoBean private ShipmentRepository shipmentRepository;
    @MockitoBean private VehicleService vehicleService;
    @MockitoBean private RouteService routeService;
    @MockitoBean private DriverService driverService;
    @MockitoBean private DriverOperationsService driverOperationsService;
    @MockitoBean private DeliveryService deliveryService;
    @MockitoBean private DispatcherAiService dispatcherAiService;
    @MockitoBean private OperationsAssistantService operationsAssistantService;

    private User driverUser;
    private String driverTokenV0;

    @BeforeEach
    void setup() {
        driverUser = User.builder()
                .id("USR-DRV")
                .email("driver@fleetops.com")
                .password("x")
                .role(Role.DRIVER)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .active(true)
                .tokenVersion(0L)
                .build();

        when(userRepository.findByEmailIgnoreCase("driver@fleetops.com")).thenReturn(Optional.of(driverUser));
        driverTokenV0 = jwtUtil.generateToken(driverUser);
    }

    @Test
    void revokedJwtIsRejectedAfterTokenVersionIncrement() throws Exception {
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + driverTokenV0))
                .andExpect(status().isOk());

        driverUser.revokeTokens();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + driverTokenV0))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unauthenticatedProtectedAuthAndRoleEndpointsReturn401Or403() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/warehouses").header("Authorization", "Bearer " + driverTokenV0))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/vehicles/available").header("Authorization", "Bearer " + driverTokenV0))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/ai/dispatcher/recovery/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shipmentId\":\"SH-1\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidCustomerRatingReturns400InsteadOf500() throws Exception {
        mockMvc.perform(post("/api/driver/deliveries/DL-1/feedback")
                        .header("Authorization", "Bearer " + driverTokenV0)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerRating\":\"not-a-number\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void corsPreflightAndLoginAllowVercelProductionOriginAndRejectUntrustedOrigin() throws Exception {
        String vercelOrigin = "https://fleetops-frontend-nine.vercel.app";

        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", vercelOrigin)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "Authorization, Content-Type, Accept, Origin"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", vercelOrigin))
                .andExpect(header().string("Access-Control-Allow-Methods", containsString("POST")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("Authorization")))
                .andExpect(header().string("Access-Control-Allow-Headers", containsString("Content-Type")));

        when(authService.login(any(), any())).thenReturn(
                com.fleetops.dto.LoginResponse.builder().token("jwt-test-token").build()
        );

        mockMvc.perform(post("/api/auth/login")
                        .header("Origin", vercelOrigin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"driver@fleetops.com\",\"password\":\"Secret#123\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", vercelOrigin));

        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "https://untrusted.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
