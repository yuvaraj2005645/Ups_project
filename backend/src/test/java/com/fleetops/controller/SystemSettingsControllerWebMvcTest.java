package com.fleetops.controller;

import com.fleetops.config.CorsConfig;
import com.fleetops.dto.SystemSettingsDto;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.Role;
import com.fleetops.model.User;
import com.fleetops.model.UserApprovalStatus;
import com.fleetops.repository.UserRepository;
import com.fleetops.security.JwtAuthFilter;
import com.fleetops.security.JwtUtil;
import com.fleetops.security.SecurityConfig;
import com.fleetops.security.UserDetailsServiceImpl;
import com.fleetops.service.SystemSettingsService;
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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = SystemSettingsController.class)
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
class SystemSettingsControllerWebMvcTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;

    @MockitoBean private SystemSettingsService systemSettingsService;
    @MockitoBean private UserRepository userRepository;

    private String adminToken;
    private String dispatcherToken;
    private String driverToken;

    @BeforeEach
    void setup() {
        User admin = User.builder()
                .id("USR-ADM").email("admin@fleetops.com").password("x")
                .role(Role.ADMIN).approvalStatus(UserApprovalStatus.APPROVED).active(true).tokenVersion(0L).build();
        User dispatcher = User.builder()
                .id("USR-DSP").email("disp@fleetops.com").password("x")
                .role(Role.DISPATCHER).approvalStatus(UserApprovalStatus.APPROVED).active(true).tokenVersion(0L).build();
        User driver = User.builder()
                .id("USR-DRV").email("drv@fleetops.com").password("x")
                .role(Role.DRIVER).approvalStatus(UserApprovalStatus.APPROVED).active(true).tokenVersion(0L).build();

        when(userRepository.findByEmailIgnoreCase("admin@fleetops.com")).thenReturn(Optional.of(admin));
        when(userRepository.findByEmailIgnoreCase("disp@fleetops.com")).thenReturn(Optional.of(dispatcher));
        when(userRepository.findByEmailIgnoreCase("drv@fleetops.com")).thenReturn(Optional.of(driver));

        adminToken = jwtUtil.generateToken(admin);
        dispatcherToken = jwtUtil.generateToken(dispatcher);
        driverToken = jwtUtil.generateToken(driver);
    }

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/settings"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void dispatcherAndDriverAreForbiddenFromSettings() throws Exception {
        mockMvc.perform(get("/api/settings").header("Authorization", "Bearer " + dispatcherToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/settings").header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanGetAndUpdateValidSettings() throws Exception {
        SystemSettingsDto dto = SystemSettingsDto.builder()
                .companyName("FleetOps Global")
                .supportEmail("ops@fleetops.com")
                .timezone("UTC")
                .currency("USD ($)")
                .unitSystem("METRIC")
                .emailNotifications(true)
                .capacityThresholdAlert(88)
                .licenseExpiryWarningDays(45)
                .defaultMapLat(13.0827)
                .defaultMapLng(80.2707)
                .defaultMapZoom(11)
                .build();

        when(systemSettingsService.getSettings()).thenReturn(dto);
        when(systemSettingsService.updateSettings(any(SystemSettingsDto.class), eq("admin@fleetops.com"))).thenReturn(dto);

        mockMvc.perform(get("/api/settings").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.companyName").value("FleetOps Global"));

        String payload = """
                {
                  "companyName": "FleetOps Global",
                  "supportEmail": "ops@fleetops.com",
                  "timezone": "UTC",
                  "currency": "USD ($)",
                  "unitSystem": "METRIC",
                  "emailNotifications": true,
                  "capacityThresholdAlert": 88,
                  "licenseExpiryWarningDays": 45,
                  "defaultMapLat": 13.0827,
                  "defaultMapLng": 80.2707,
                  "defaultMapZoom": 11
                }
                """;

        mockMvc.perform(put("/api/settings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.capacityThresholdAlert").value(88));
    }

    @Test
    void invalidSettingsPayloadReturns400() throws Exception {
        String invalidPayload = """
                {
                  "companyName": "",
                  "supportEmail": "not-an-email",
                  "timezone": "UTC",
                  "currency": "USD ($)",
                  "unitSystem": "UNKNOWN",
                  "emailNotifications": true,
                  "capacityThresholdAlert": 200,
                  "licenseExpiryWarningDays": 1,
                  "defaultMapLat": 13.0827,
                  "defaultMapLng": 80.2707,
                  "defaultMapZoom": 11
                }
                """;

        mockMvc.perform(put("/api/settings")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest());
    }
}
