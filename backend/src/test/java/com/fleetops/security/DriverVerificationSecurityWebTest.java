package com.fleetops.security;

import com.fleetops.config.CorsConfig;
import com.fleetops.controller.DriverController;
import com.fleetops.exception.GlobalExceptionHandler;
import com.fleetops.model.*;
import com.fleetops.repository.UserRepository;
import com.fleetops.service.DriverService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {DriverController.class})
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
class DriverVerificationSecurityWebTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoBean private UserRepository userRepository;
    @MockitoBean private DriverService driverService;

    private User driverUser;
    private User superAdminUser;
    private Driver ownDriver;
    private Driver otherDriver;

    private String driverToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        driverUser = User.builder()
                .id("USR-DRV-1")
                .name("Alex Driver")
                .email("driver1@fleetops.com")
                .password(passwordEncoder.encode("DriverPass#123"))
                .role(Role.DRIVER)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .active(true)
                .tokenVersion(0L)
                .build();

        superAdminUser = User.builder()
                .id("USR-SA-1")
                .name("Super Admin")
                .email("superadmin@fleetops.com")
                .password(passwordEncoder.encode("SuperAdmin#123"))
                .role(Role.SUPER_ADMIN)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .active(true)
                .tokenVersion(0L)
                .build();

        ownDriver = Driver.builder()
                .id("DR-1")
                .userId("USR-DRV-1")
                .name("Alex Driver")
                .email("driver1@fleetops.com")
                .verificationStatus(DriverVerificationStatus.PROFILE_INCOMPLETE)
                .status(DriverStatus.INACTIVE)
                .build();

        otherDriver = Driver.builder()
                .id("DR-2")
                .userId("USR-DRV-2")
                .name("Other Driver")
                .email("driver2@fleetops.com")
                .verificationStatus(DriverVerificationStatus.VERIFIED)
                .status(DriverStatus.AVAILABLE)
                .build();

        when(userRepository.findByEmailIgnoreCase("driver1@fleetops.com")).thenReturn(Optional.of(driverUser));
        when(userRepository.findByEmailIgnoreCase("superadmin@fleetops.com")).thenReturn(Optional.of(superAdminUser));
        when(driverService.findByEmail("driver1@fleetops.com")).thenReturn(ownDriver);
        when(driverService.getById("DR-1")).thenReturn(ownDriver);
        when(driverService.getById("DR-2")).thenReturn(otherDriver);

        driverToken = jwtUtil.generateToken(driverUser);
        adminToken = jwtUtil.generateToken(superAdminUser);
    }

    @Test
    void driverCanAccessOwnProfileButBlockedFromOtherDriversAndVerifyEndpoint() throws Exception {
        mockMvc.perform(get("/api/drivers/me")
                        .header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value("DR-1"));

        mockMvc.perform(get("/api/drivers/DR-2")
                        .header("Authorization", "Bearer " + driverToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/drivers/DR-1/verify")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"VERIFIED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsExpiredTokenInvalidDateAndTranslatesDbConstraintMessages() throws Exception {
        JwtUtil expiredJwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(expiredJwtUtil, "secret",
                "TestOnlyStrongSecretKeyForFleetOpsIntegrationSuite2026With64CharsMinimum!");
        ReflectionTestUtils.setField(expiredJwtUtil, "expiration", -1000L);
        String expiredToken = expiredJwtUtil.generateToken(driverUser);

        mockMvc.perform(post("/api/drivers/me/credentials")
                        .header("Authorization", "Bearer " + expiredToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/drivers/me/credentials")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"licenseExpiry\":\"not-a-date\"}"))
                .andExpect(status().isBadRequest());

        when(driverService.updateMyProfile(eq("DR-1"), any())).thenThrow(
                new DataIntegrityViolationException("duplicate key",
                        new RuntimeException("ERROR: duplicate key value violates unique constraint \"drivers_license_number_key\""))
        );

        mockMvc.perform(post("/api/drivers/me/credentials")
                        .header("Authorization", "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"+919999999999\",\"licenseNumber\":\"TN-01-DUP\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This driving license number is already registered to another driver."));
    }

    @Test
    void superAdminCanApproveDriverVerification() throws Exception {
        Driver verified = Driver.builder()
                .id("DR-1")
                .name("Alex Driver")
                .email("driver1@fleetops.com")
                .licenseExpiry(LocalDate.now().plusYears(2))
                .verificationStatus(DriverVerificationStatus.VERIFIED)
                .status(DriverStatus.AVAILABLE)
                .build();
        when(driverService.verifyDriver(eq("DR-1"), any(), eq("superadmin@fleetops.com"))).thenReturn(verified);

        mockMvc.perform(patch("/api/drivers/DR-1/verify")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"VERIFIED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.verificationStatus").value("VERIFIED"))
                .andExpect(jsonPath("$.data.status").value("AVAILABLE"));
    }
}
