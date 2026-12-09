package com.fleetops.service;

import com.fleetops.dto.EmailDispatchResult;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class EmailServiceTest {

    @Test
    @DisplayName("Unconfigured Gmail API returns UNAVAILABLE result for welcome email without throwing")
    void welcomeEmailWhenGmailUnconfiguredReturnsUnavailable() {
        EmailService emailService = new EmailService(new EmailTemplateService());

        UserDTO user = UserDTO.builder()
                .id("USR-1")
                .name("Test Driver")
                .email("driver@fleetops.com")
                .role(Role.DRIVER)
                .active(true)
                .createdAt(LocalDateTime.now())
                .build();

        EmailDispatchResult result = emailService.sendWelcomeEmail(user);
        assertEquals(EmailDispatchResult.Status.UNAVAILABLE, result.getStatus());
        assertFalse(result.isSent());
    }

    @Test
    @DisplayName("Unconfigured Gmail API throws BusinessRuleException for OTP reset email")
    void otpEmailWhenGmailUnconfiguredThrowsBusinessRuleException() {
        EmailService emailService = new EmailService(new EmailTemplateService());

        BusinessRuleException ex = assertThrows(
                BusinessRuleException.class,
                () -> emailService.sendOtpEmail("driver@fleetops.com", "123456")
        );
        assertTrue(ex.getMessage().contains("Unable to send the verification email"));
    }

    @Test
    @DisplayName("Registration pending, approval, OTP, and password-reset confirmation emails dispatch via Gmail API")
    void registrationApprovalOtpAndSecurityEmailsDispatchViaGmailApi() throws Exception {
        GmailApiEmailService gmailApiEmailService = mock(GmailApiEmailService.class);
        GmailOAuthService gmailOAuthService = mock(GmailOAuthService.class);
        when(gmailApiEmailService.isConfigured()).thenReturn(true);
        when(gmailOAuthService.isReady()).thenReturn(true);
        when(gmailApiEmailService.sendEmail(anyString(), anyString(), any())).thenReturn("gmail-msg-999");

        EmailService emailService = new EmailService(new EmailTemplateService(), gmailApiEmailService, gmailOAuthService);

        UserDTO user = UserDTO.builder()
                .id("USR-2")
                .name("Priya Dispatcher")
                .email("priya@example.com")
                .role(Role.DISPATCHER)
                .createdAt(LocalDateTime.now())
                .build();

        EmailDispatchResult pending = emailService.sendRegistrationPendingEmail(user);
        assertTrue(pending.isSent());
        assertEquals(EmailDispatchResult.Status.SENT, pending.getStatus());

        EmailDispatchResult approved = emailService.sendAccountApprovedEmail(user);
        assertTrue(approved.isSent());
        assertEquals(EmailDispatchResult.Status.SENT, approved.getStatus());

        assertDoesNotThrow(() -> emailService.sendOtpEmail("priya@example.com", "654321"));

        emailService.sendSecurityAlertEmailAsync(
                "priya@example.com",
                "Priya Dispatcher",
                "Password Reset Completed",
                "Your FleetOps account password was reset."
        );

        verify(gmailApiEmailService, times(4)).sendEmail(eq("priya@example.com"), anyString(), any());
    }

    @Test
    @DisplayName("Gmail API rejection returns FAILED for registration/approval and throws on OTP")
    void gmailApiRejectionDoesNotClaimSuccess() throws Exception {
        GmailApiEmailService gmailApiEmailService = mock(GmailApiEmailService.class);
        GmailOAuthService gmailOAuthService = mock(GmailOAuthService.class);
        when(gmailApiEmailService.isConfigured()).thenReturn(true);
        when(gmailOAuthService.isReady()).thenReturn(true);
        when(gmailApiEmailService.sendEmail(anyString(), anyString(), any()))
                .thenThrow(new IllegalStateException("Gmail API rejected delivery with HTTP 403"));

        EmailService emailService = new EmailService(new EmailTemplateService(), gmailApiEmailService, gmailOAuthService);

        UserDTO user = UserDTO.builder()
                .id("USR-3")
                .name("Ravi Driver")
                .email("ravi@example.com")
                .role(Role.DRIVER)
                .createdAt(LocalDateTime.now())
                .build();

        EmailDispatchResult pending = emailService.sendRegistrationPendingEmail(user);
        assertFalse(pending.isSent());
        assertEquals(EmailDispatchResult.Status.FAILED, pending.getStatus());

        assertThrows(BusinessRuleException.class,
                () -> emailService.sendOtpEmail("ravi@example.com", "654321"));
    }

    @Test
    @DisplayName("Registration welcome email dispatches via Gmail API when DB-backed Gmail OAuth is authorized")
    void welcomeEmailDispatchesWhenDatabaseBackedOAuthReady() throws Exception {
        GmailApiEmailService gmailApiEmailService = mock(GmailApiEmailService.class);
        GmailOAuthService gmailOAuthService = mock(GmailOAuthService.class);
        when(gmailApiEmailService.isConfigured()).thenReturn(true);
        when(gmailOAuthService.isReady()).thenReturn(true);
        when(gmailApiEmailService.sendEmail(anyString(), anyString(), any())).thenReturn("gmail-welcome-001");

        EmailService emailService = new EmailService(new EmailTemplateService(), gmailApiEmailService, gmailOAuthService);
        UserDTO user = UserDTO.builder()
                .id("USR-9")
                .name("Kavya Driver")
                .email("kavya@example.com")
                .role(Role.DRIVER)
                .createdAt(LocalDateTime.now())
                .build();

        EmailDispatchResult welcome = emailService.sendWelcomeEmail(user);
        assertTrue(welcome.isSent());
        assertEquals(EmailDispatchResult.Status.SENT, welcome.getStatus());
        verify(gmailApiEmailService, times(1)).sendEmail(eq("kavya@example.com"), anyString(), any());
    }
}
