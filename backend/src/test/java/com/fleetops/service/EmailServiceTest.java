package com.fleetops.service;

import com.fleetops.dto.EmailDispatchResult;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

public class EmailServiceTest {

    @Test
    @DisplayName("Unconfigured SMTP returns UNAVAILABLE result for welcome email without throwing")
    void welcomeEmailWhenSmtpUnconfiguredReturnsUnavailable() {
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
    @DisplayName("Unconfigured SMTP throws BusinessRuleException for OTP reset email")
    void otpEmailWhenSmtpUnconfiguredThrowsBusinessRuleException() {
        EmailService emailService = new EmailService(new EmailTemplateService());

        BusinessRuleException ex = assertThrows(
                BusinessRuleException.class,
                () -> emailService.sendOtpEmail("driver@fleetops.com", "123456")
        );
        assertTrue(ex.getMessage().contains("Unable to send the verification email"));
    }
}
