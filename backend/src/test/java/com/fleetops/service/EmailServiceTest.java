package com.fleetops.service;

import com.fleetops.dto.EmailDispatchResult;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class EmailServiceTest {

    @Test
    @DisplayName("Unconfigured email provider returns UNAVAILABLE result for welcome email without throwing")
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
    @DisplayName("Unconfigured email provider throws BusinessRuleException for OTP reset email")
    void otpEmailWhenSmtpUnconfiguredThrowsBusinessRuleException() {
        EmailService emailService = new EmailService(new EmailTemplateService());

        BusinessRuleException ex = assertThrows(
                BusinessRuleException.class,
                () -> emailService.sendOtpEmail("driver@fleetops.com", "123456")
        );
        assertTrue(ex.getMessage().contains("Unable to send the verification email"));
    }

    @Test
    @DisplayName("Auto provider resolution prioritizes HTTPS API providers over SMTP for Render compatibility")
    void autoProviderPrioritizesHttpsApiOverSmtp() {
        EmailService emailService = new EmailService(new EmailTemplateService());
        ReflectionTestUtils.setField(emailService, "mailFrom", "sender@fleetops.com");
        ReflectionTestUtils.setField(emailService, "mailUsername", "sender@fleetops.com");
        ReflectionTestUtils.setField(emailService, "mailPassword", "app-password");

        assertEquals(EmailService.MailProvider.SMTP, emailService.resolveActiveProvider());

        ReflectionTestUtils.setField(emailService, "sendgridApiKey", "sg-key");
        assertEquals(EmailService.MailProvider.SENDGRID, emailService.resolveActiveProvider());

        ReflectionTestUtils.setField(emailService, "resendApiKey", "re-key");
        assertEquals(EmailService.MailProvider.RESEND, emailService.resolveActiveProvider());

        ReflectionTestUtils.setField(emailService, "brevoApiKey", "xkeysib-key");
        assertEquals(EmailService.MailProvider.BREVO, emailService.resolveActiveProvider());

        ReflectionTestUtils.setField(emailService, "mailEnabled", false);
        assertEquals(EmailService.MailProvider.NONE, emailService.resolveActiveProvider());
        assertFalse(emailService.isConfigured());
    }

    @Test
    @DisplayName("Brevo HTTPS API sends registration pending email successfully and returns SENT")
    @SuppressWarnings("unchecked")
    void brevoHttpsProviderSendsPendingEmail() throws Exception {
        EmailService emailService = new EmailService(new EmailTemplateService());
        ReflectionTestUtils.setField(emailService, "brevoApiKey", "xkeysib-test-key");
        ReflectionTestUtils.setField(emailService, "mailFrom", "noreply@fleetops.com");

        HttpClient mockClient = mock(HttpClient.class);
        HttpResponse<String> mockResponse = mock(HttpResponse.class);
        when(mockResponse.statusCode()).thenReturn(201);
        when(mockResponse.body()).thenReturn("{\"messageId\":\"<msg-1>\"}");
        when(mockClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(mockResponse);
        emailService.setHttpClientForTesting(mockClient);

        UserDTO user = UserDTO.builder()
                .id("USR-2")
                .name("Priya Dispatcher")
                .email("priya@example.com")
                .role(Role.DISPATCHER)
                .createdAt(LocalDateTime.now())
                .build();

        EmailDispatchResult result = emailService.sendRegistrationPendingEmail(user);
        assertEquals(EmailDispatchResult.Status.SENT, result.getStatus());
        assertTrue(result.isSent());

        ArgumentCaptor<HttpRequest> reqCaptor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(mockClient).send(reqCaptor.capture(), any(HttpResponse.BodyHandler.class));
        assertEquals("https://api.brevo.com/v3/smtp/email", reqCaptor.getValue().uri().toString());
        assertEquals("xkeysib-test-key", reqCaptor.getValue().headers().firstValue("api-key").orElse(""));
    }

    @Test
    @DisplayName("Rejected HTTPS provider response returns FAILED and never claims email was sent")
    @SuppressWarnings("unchecked")
    void rejectedHttpsProviderReturnsFailedAndThrowsOnOtp() throws Exception {
        EmailService emailService = new EmailService(new EmailTemplateService());
        ReflectionTestUtils.setField(emailService, "resendApiKey", "re-invalid-key");
        ReflectionTestUtils.setField(emailService, "mailFrom", "noreply@fleetops.com");

        HttpClient mockClient = mock(HttpClient.class);
        HttpResponse<String> mockResponse = mock(HttpResponse.class);
        when(mockResponse.statusCode()).thenReturn(403);
        when(mockResponse.body()).thenReturn("{\"message\":\"Domain not verified\"}");
        when(mockClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(mockResponse);
        emailService.setHttpClientForTesting(mockClient);

        UserDTO user = UserDTO.builder()
                .id("USR-3")
                .name("Ravi Driver")
                .email("ravi@example.com")
                .role(Role.DRIVER)
                .createdAt(LocalDateTime.now())
                .build();

        EmailDispatchResult pendingResult = emailService.sendRegistrationPendingEmail(user);
        assertEquals(EmailDispatchResult.Status.FAILED, pendingResult.getStatus());
        assertFalse(pendingResult.isSent());

        assertThrows(BusinessRuleException.class,
                () -> emailService.sendOtpEmail("ravi@example.com", "654321"));
    }
}
