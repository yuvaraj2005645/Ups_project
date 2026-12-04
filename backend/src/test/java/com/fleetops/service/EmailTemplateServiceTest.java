package com.fleetops.service;

import com.fleetops.dto.UserDTO;
import com.fleetops.model.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

public class EmailTemplateServiceTest {

    private final EmailTemplateService templateService = new EmailTemplateService();

    @Test
    @DisplayName("OTP Email Template includes brand identity, OTP digits, expiry duration, and security warnings")
    void otpTemplateContainsRequiredSecurityElements() {
        EmailTemplateService.RenderedEmail rendered = templateService.buildOtpEmail("351464", 5);

        assertEquals("Your FleetOps Security Verification Code", rendered.subject());
        assertTrue(rendered.htmlBody().contains("FleetOps"));
        assertTrue(rendered.htmlBody().contains("Enterprise Logistics Security"));
        assertTrue(rendered.htmlBody().contains("Secure Your FleetOps Account"));
        assertTrue(rendered.htmlBody().contains("351464"));
        assertTrue(rendered.htmlBody().contains("5 minutes"));
        assertTrue(rendered.htmlBody().contains("#142B5C"));
        assertTrue(rendered.htmlBody().contains("#2563EB"));
        assertTrue(rendered.htmlBody().contains("FleetOps Security Team"));
        assertTrue(rendered.htmlBody().contains("FleetOps – Enterprise Logistics Management"));

        assertTrue(rendered.textBody().contains("351464"));
        assertTrue(rendered.textBody().contains("5 minutes"));
        assertTrue(rendered.textBody().contains("Never share this verification code"));
    }

    @Test
    @DisplayName("Welcome Email Template supports ADMIN, DISPATCHER, and DRIVER roles with accurate copy")
    void welcomeTemplateSupportsAllRolesAndNoSensitiveInfo() {
        String loginUrl = "https://fleetops.example.com/login";
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 1, 9, 30);

        UserDTO admin = UserDTO.builder()
                .id("USR-A1")
                .name("Alice Admin")
                .email("alice@fleetops.com")
                .role(Role.ADMIN)
                .active(true)
                .createdAt(createdAt)
                .build();
        EmailTemplateService.RenderedEmail adminEmail = templateService.buildWelcomeEmail(admin, loginUrl);
        assertEquals("Welcome to FleetOps – Your Account Has Been Successfully Created!", adminEmail.subject());
        assertTrue(adminEmail.htmlBody().contains("Your FleetOps administrator account has been successfully created."));
        assertTrue(adminEmail.htmlBody().contains("Administrator (ADMIN)"));
        assertTrue(adminEmail.htmlBody().contains("Access Your FleetOps Account"));
        assertTrue(adminEmail.htmlBody().contains(loginUrl));

        UserDTO dispatcher = UserDTO.builder()
                .id("USR-D1")
                .name("Priya Nair")
                .email("priya@fleetops.com")
                .role(Role.DISPATCHER)
                .active(true)
                .createdAt(createdAt)
                .build();
        EmailTemplateService.RenderedEmail dispatcherEmail = templateService.buildWelcomeEmail(dispatcher, loginUrl);
        assertTrue(dispatcherEmail.htmlBody().contains(
                "Your FleetOps dispatcher account has been successfully created. You can now coordinate shipments and delivery operations according to your permissions."));
        assertTrue(dispatcherEmail.htmlBody().contains("Dispatcher (DISPATCHER)"));

        UserDTO driver = UserDTO.builder()
                .id("USR-R1")
                .name("Ravi Kumar")
                .email("ravi@fleetops.com")
                .role(Role.DRIVER)
                .active(true)
                .createdAt(createdAt)
                .build();
        EmailTemplateService.RenderedEmail driverEmail = templateService.buildWelcomeEmail(driver, loginUrl);
        assertTrue(driverEmail.htmlBody().contains(
                "Your FleetOps driver account has been successfully created. You can now access your assigned deliveries and driver portal."));
        assertTrue(driverEmail.htmlBody().contains("Driver (DRIVER)"));
        assertTrue(driverEmail.htmlBody().contains("Hello, Ravi Kumar!"));
        assertTrue(driverEmail.htmlBody().contains("ravi@fleetops.com"));
        assertTrue(driverEmail.htmlBody().contains("Active"));
        assertTrue(driverEmail.htmlBody().contains("Welcome aboard!"));

        // Verify zero sensitive data patterns exist
        assertFalse(driverEmail.htmlBody().contains("$2a$"));
        assertFalse(driverEmail.htmlBody().contains("passwordHash"));
        assertFalse(driverEmail.htmlBody().contains("351464"));
        assertTrue(driverEmail.textBody().contains("Ravi Kumar"));
        assertTrue(driverEmail.textBody().contains(loginUrl));
    }

    @Test
    @DisplayName("Welcome Email omits login button and URL when FLEETOPS_LOGIN_URL is not configured")
    void welcomeTemplateOmitsLoginButtonWhenUrlBlank() {
        UserDTO driver = UserDTO.builder()
                .name("Ravi Kumar")
                .email("ravi@fleetops.com")
                .role(Role.DRIVER)
                .active(true)
                .createdAt(LocalDateTime.now())
                .build();

        EmailTemplateService.RenderedEmail rendered = templateService.buildWelcomeEmail(driver, "");
        assertFalse(rendered.htmlBody().contains("Access Your FleetOps Account"));
        assertFalse(rendered.htmlBody().contains("Or open in your browser:"));
        assertFalse(rendered.htmlBody().contains("localhost:5173"));
        assertFalse(rendered.textBody().contains("Access Your FleetOps Account"));
        assertFalse(rendered.textBody().contains("localhost:5173"));
    }

    @Test
    @DisplayName("Welcome Email escapes HTML special characters in user name")
    void welcomeTemplateEscapesHtml() {
        UserDTO user = UserDTO.builder()
                .name("<script>alert('xss')</script>")
                .email("safe@fleetops.com")
                .role(Role.DRIVER)
                .active(true)
                .createdAt(LocalDateTime.now())
                .build();

        EmailTemplateService.RenderedEmail rendered = templateService.buildWelcomeEmail(user, "http://localhost:5173/login");
        assertFalse(rendered.htmlBody().contains("<script>"));
        assertTrue(rendered.htmlBody().contains("&lt;script&gt;"));
    }

    @Test
    @DisplayName("Email 1 (Registration Pending) includes Amber Pending badge, Role, and login restriction")
    void registrationPendingEmailContainsRequiredContent() {
        UserDTO user = UserDTO.builder()
                .name("Yuvaraj N")
                .email("yuvaraj@example.com")
                .role(Role.DRIVER)
                .createdAt(LocalDateTime.of(2026, 12, 2, 10, 0))
                .build();

        EmailTemplateService.RenderedEmail rendered = templateService.buildRegistrationPendingEmail(user);
        assertEquals("FleetOps – Registration Successful | Awaiting Admin Approval", rendered.subject());
        assertTrue(rendered.htmlBody().contains("Pending Admin Approval"));
        assertTrue(rendered.htmlBody().contains("#FFFBEB"));
        assertTrue(rendered.htmlBody().contains("#142B5C"));
        assertTrue(rendered.htmlBody().contains("Yuvaraj N"));
        assertTrue(rendered.htmlBody().contains("yuvaraj@example.com"));
        assertTrue(rendered.htmlBody().contains("Driver"));
        assertTrue(rendered.textBody().contains("cannot log in to the FleetOps portal until your account is approved"));
    }

    @Test
    @DisplayName("Email 2 (Account Approved) includes Green badge, role guidance, and Login button URL")
    void accountApprovedEmailContainsLoginButtonAndRoleGuidance() {
        UserDTO driver = UserDTO.builder().name("Yuvaraj N").email("yuvaraj@example.com").role(Role.DRIVER).build();
        EmailTemplateService.RenderedEmail drvEmail = templateService.buildAccountApprovedEmail(driver, "http://localhost:5173/login");

        assertEquals("FleetOps – Your Account Has Been Approved! You Can Now Log In", drvEmail.subject());
        assertTrue(drvEmail.htmlBody().contains("#ECFDF5"));
        assertTrue(drvEmail.htmlBody().contains("Log In to FleetOps Portal"));
        assertTrue(drvEmail.htmlBody().contains("http://localhost:5173/login"));
        assertTrue(drvEmail.textBody().contains("complete your Driver Profile"));

        UserDTO dispatcher = UserDTO.builder().name("Priya").email("priya@example.com").role(Role.DISPATCHER).build();
        EmailTemplateService.RenderedEmail dispEmail = templateService.buildAccountApprovedEmail(dispatcher, "http://localhost:5173/login");
        assertTrue(dispEmail.textBody().contains("Dispatcher Portal"));
    }

    @Test
    @DisplayName("Rejection Email & Admin Alert Email include exact headers and safe content")
    void rejectionAndAdminAlertEmails() {
        UserDTO driver = UserDTO.builder()
                .name("Yuvaraj N").email("yuvaraj@example.com").role(Role.DRIVER)
                .createdAt(LocalDateTime.of(2026, 12, 2, 10, 0)).build();

        EmailTemplateService.RenderedEmail rej = templateService.buildAccountRejectedEmail(driver, "Incomplete details");
        assertEquals("FleetOps – Registration Review Update", rej.subject());
        assertTrue(rej.htmlBody().contains("Incomplete details"));

        EmailTemplateService.RenderedEmail alert = templateService.buildAdminNewUserAlertEmail(driver, "http://localhost:5173/users?tab=PENDING");
        assertEquals("New User Registration – Approval Required", alert.subject());
        assertTrue(alert.textBody().contains("A new Driver has registered and is waiting for approval."));
        assertTrue(alert.htmlBody().contains("http://localhost:5173/users?tab=PENDING"));
    }
}
