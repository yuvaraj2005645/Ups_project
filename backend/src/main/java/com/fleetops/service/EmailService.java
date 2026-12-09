package com.fleetops.service;

import com.fleetops.dto.EmailDispatchResult;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.BusinessRuleException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

/**
 * Central FleetOps transactional email service.
 * Dispatches all emails exclusively via GmailApiEmailService (Gmail API over HTTPS).
 */
@Slf4j
@Service
public class EmailService {

    private final EmailTemplateService emailTemplateService;
    private final GmailApiEmailService gmailApiEmailService;
    private final GmailOAuthService gmailOAuthService;

    @Value("${fleetops.app.base-url:}")
    private String appBaseUrl = "";

    @Value("${fleetops.app.login-url:}")
    private String loginUrl = "";

    @Value("${fleetops.auth.otp-expiry-minutes:5}")
    private int otpExpiryMinutes = 5;

    @Autowired
    public EmailService(
            EmailTemplateService emailTemplateService,
            GmailApiEmailService gmailApiEmailService,
            GmailOAuthService gmailOAuthService
    ) {
        this.emailTemplateService = emailTemplateService != null ? emailTemplateService : new EmailTemplateService();
        this.gmailApiEmailService = gmailApiEmailService;
        this.gmailOAuthService = gmailOAuthService;
    }

    public EmailService(EmailTemplateService emailTemplateService) {
        this(emailTemplateService, null, null);
    }

    public EmailService() {
        this(new EmailTemplateService(), null, null);
    }

    public boolean isConfigured() {
        return gmailApiEmailService != null
                && gmailApiEmailService.isConfigured()
                && (gmailOAuthService == null || gmailOAuthService.isReady());
    }

    private String describeConfigurationIssue() {
        if (gmailOAuthService != null) {
            return gmailOAuthService.describeConfigurationIssue();
        }
        if (gmailApiEmailService != null) {
            return gmailApiEmailService.describeConfigurationIssue();
        }
        return "GmailApiEmailService bean is not wired";
    }

    /**
     * Sends a real 6-digit password reset OTP email via Gmail API over HTTPS.
     * Throws BusinessRuleException if Gmail API is unconfigured or rejects delivery.
     * Never logs or exposes the OTP code or OAuth credentials.
     */
    public void sendOtpEmail(String toEmail, String otp) {
        if (!isConfigured()) {
            log.error("[FleetOps Email Service] Gmail API OAuth2 delivery is disabled or not configured ({}).",
                    describeConfigurationIssue());
            throw new BusinessRuleException("Unable to send the verification email right now. Please try again later.");
        }

        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildOtpEmail(otp, otpExpiryMinutes);

        try {
            String messageId = gmailApiEmailService.sendEmail(toEmail, "FleetOps Security Team", rendered);
            log.info("[FleetOps Email Service] Password reset verification email dispatched via Gmail API (messageId={}).", messageId);
        } catch (Exception e) {
            log.error("[FleetOps Email Service] Password reset OTP Gmail API dispatch error: {}", e.getMessage());
            throw new BusinessRuleException("Unable to send the verification email right now. Please try again later.");
        }
    }

    @Async("emailTaskExecutor")
    public CompletableFuture<EmailDispatchResult> sendWelcomeEmailAsync(UserDTO user) {
        return CompletableFuture.completedFuture(sendWelcomeEmail(user));
    }

    public EmailDispatchResult sendWelcomeEmail(UserDTO user) {
        if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
            log.warn("[FleetOps Email Service] Skipping welcome email: recipient email is missing.");
            return EmailDispatchResult.failed();
        }

        if (!isConfigured()) {
            log.warn("[FleetOps Email Service] Gmail API unavailable; skipping welcome email for role {} ({}).",
                    user.getRole(), describeConfigurationIssue());
            return EmailDispatchResult.unavailable();
        }

        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildWelcomeEmail(user, resolveLoginUrl());

        try {
            String messageId = gmailApiEmailService.sendEmail(user.getEmail(), "FleetOps Security & Support Team", rendered);
            log.info("[FleetOps Email Service] Registration welcome email dispatched for user ID {} ({}, messageId={}).",
                    user.getId(), user.getRole(), messageId);
            return EmailDispatchResult.sent();
        } catch (Exception e) {
            log.error("[FleetOps Email Service] Failed to dispatch welcome email for user ID {}: {}",
                    user.getId(), e.getMessage());
            return EmailDispatchResult.failed();
        }
    }

    @Async("emailTaskExecutor")
    public CompletableFuture<EmailDispatchResult> sendRegistrationPendingEmailAsync(UserDTO user) {
        return CompletableFuture.completedFuture(sendRegistrationPendingEmail(user));
    }

    public EmailDispatchResult sendRegistrationPendingEmail(UserDTO user) {
        if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
            return EmailDispatchResult.failed();
        }
        if (!isConfigured()) {
            log.warn("[FleetOps Email Service] Gmail API unavailable; skipping registration pending email for user ID {} ({}).",
                    user.getId(), describeConfigurationIssue());
            return EmailDispatchResult.unavailable();
        }
        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildRegistrationPendingEmail(user);
        try {
            String messageId = gmailApiEmailService.sendEmail(user.getEmail(), "FleetOps Administration Team", rendered);
            log.info("[FleetOps Email Service] Registration pending-approval email sent for user ID {} ({}, messageId={}).",
                    user.getId(), user.getRole(), messageId);
            return EmailDispatchResult.sent();
        } catch (Exception e) {
            log.error("[FleetOps Email Service] Failed sending registration pending email for user ID {}: {}",
                    user.getId(), e.getMessage());
            return EmailDispatchResult.failed();
        }
    }

    @Async("emailTaskExecutor")
    public CompletableFuture<EmailDispatchResult> sendAccountApprovedEmailAsync(UserDTO user) {
        return CompletableFuture.completedFuture(sendAccountApprovedEmail(user));
    }

    public EmailDispatchResult sendAccountApprovedEmail(UserDTO user) {
        if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
            return EmailDispatchResult.failed();
        }
        if (!isConfigured()) {
            log.warn("[FleetOps Email Service] Gmail API unavailable; skipping approval email for user ID {} ({}).",
                    user.getId(), describeConfigurationIssue());
            return EmailDispatchResult.unavailable();
        }
        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildAccountApprovedEmail(user, resolveLoginUrl());
        try {
            String messageId = gmailApiEmailService.sendEmail(user.getEmail(), "FleetOps Administration Team", rendered);
            log.info("[FleetOps Email Service] Account approval email sent for user ID {} ({}, messageId={}).",
                    user.getId(), user.getRole(), messageId);
            return EmailDispatchResult.sent();
        } catch (Exception e) {
            log.error("[FleetOps Email Service] Failed sending approval email for user ID {}: {}",
                    user.getId(), e.getMessage());
            return EmailDispatchResult.failed();
        }
    }

    @Async("emailTaskExecutor")
    public CompletableFuture<EmailDispatchResult> sendAccountRejectedEmailAsync(UserDTO user, String reason) {
        return CompletableFuture.completedFuture(sendAccountRejectedEmail(user, reason));
    }

    public EmailDispatchResult sendAccountRejectedEmail(UserDTO user, String reason) {
        if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
            return EmailDispatchResult.failed();
        }
        if (!isConfigured()) {
            log.warn("[FleetOps Email Service] Gmail API unavailable; skipping rejection email for user ID {} ({}).",
                    user.getId(), describeConfigurationIssue());
            return EmailDispatchResult.unavailable();
        }
        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildAccountRejectedEmail(user, reason);
        try {
            String messageId = gmailApiEmailService.sendEmail(user.getEmail(), "FleetOps Administration Team", rendered);
            log.info("[FleetOps Email Service] Account rejection email sent for user ID {} ({}, messageId={}).",
                    user.getId(), user.getRole(), messageId);
            return EmailDispatchResult.sent();
        } catch (Exception e) {
            log.error("[FleetOps Email Service] Failed sending rejection email for user ID {}: {}",
                    user.getId(), e.getMessage());
            return EmailDispatchResult.failed();
        }
    }

    @Async("emailTaskExecutor")
    public void sendAdminNewUserNotificationEmailAsync(String adminEmail, UserDTO newUser) {
        if (adminEmail == null || adminEmail.isBlank() || newUser == null || !isConfigured()) {
            return;
        }
        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildAdminNewUserAlertEmail(newUser, resolveApprovalsUrl());
        try {
            String messageId = gmailApiEmailService.sendEmail(adminEmail, "FleetOps Registration Monitor", rendered);
            log.info("[FleetOps Email Service] Admin alert email dispatched for new user ID {} (messageId={}).",
                    newUser.getId(), messageId);
        } catch (Exception e) {
            log.warn("[FleetOps Email Service] Failed sending admin registration alert for user ID {}: {}",
                    newUser.getId(), e.getMessage());
        }
    }

    public void sendTwoFactorOtpEmail(String toEmail, String otp, String purposeLabel) {
        if (!isConfigured()) {
            log.error("[FleetOps Email Service] Gmail API OAuth2 delivery is disabled or not configured ({}).",
                    describeConfigurationIssue());
            throw new BusinessRuleException("Email delivery is not configured on the server.");
        }
        EmailTemplateService.RenderedEmail rendered =
                emailTemplateService.buildTwoFactorOtpEmail(otp, otpExpiryMinutes, purposeLabel);
        try {
            String messageId = gmailApiEmailService.sendEmail(toEmail, "FleetOps Security Team", rendered);
            log.info("[FleetOps Email Service] Two-factor OTP verification email dispatched via Gmail API (messageId={}).", messageId);
        } catch (Exception e) {
            log.error("[FleetOps Email Service] Two-factor OTP Gmail API dispatch error: {}", e.getMessage());
            throw new BusinessRuleException("Unable to send verification code email right now. Please try again later.");
        }
    }

    @Async("emailTaskExecutor")
    public void sendSecurityAlertEmailAsync(String toEmail, String userName, String eventTitle, String eventSummary) {
        if (toEmail == null || toEmail.isBlank() || !isConfigured()) {
            return;
        }
        EmailTemplateService.RenderedEmail rendered =
                emailTemplateService.buildSecurityAlertEmail(userName, eventTitle, eventSummary);
        try {
            String messageId = gmailApiEmailService.sendEmail(toEmail, "FleetOps Security Alerts", rendered);
            log.info("[FleetOps Email Service] Security alert email dispatched ({}, messageId={}).", eventTitle, messageId);
        } catch (Exception e) {
            log.warn("[FleetOps Email Service] Failed sending security alert email ({}): {}", eventTitle, e.getMessage());
        }
    }

    public EmailDispatchResult sendAdminInvitationEmail(
            String toEmail,
            String invitedName,
            com.fleetops.model.Role role,
            String inviterName,
            String inviterEmail,
            String invitationLink,
            java.time.LocalDateTime expiresAt
    ) {
        if (toEmail == null || toEmail.isBlank()) {
            return EmailDispatchResult.failed();
        }
        if (!isConfigured()) {
            log.warn("[FleetOps Email Service] Gmail API unavailable; skipping admin invitation email to {} ({}).",
                    toEmail, describeConfigurationIssue());
            return EmailDispatchResult.unavailable();
        }
        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildAdminInvitationEmail(
                invitedName,
                toEmail,
                role,
                inviterName,
                inviterEmail,
                invitationLink,
                expiresAt
        );
        try {
            String messageId = gmailApiEmailService.sendEmail(toEmail, "FleetOps Access Governance", rendered);
            log.info("[FleetOps Email Service] Admin invitation email dispatched to {} ({}, messageId={}).",
                    toEmail, role, messageId);
            return EmailDispatchResult.sent();
        } catch (Exception e) {
            log.error("[FleetOps Email Service] Failed sending admin invitation email to {}: {}", toEmail, e.getMessage());
            return EmailDispatchResult.failed();
        }
    }

    public String resolveInvitationUrl(String rawToken) {
        String encodedToken = java.net.URLEncoder.encode(rawToken, java.nio.charset.StandardCharsets.UTF_8);
        String base = resolveAppBaseUrl();
        if (!base.isBlank()) {
            return base + "/accept-invitation?token=" + encodedToken;
        }
        return "http://localhost:5173/accept-invitation?token=" + encodedToken;
    }

    private String resolveAppBaseUrl() {
        if (appBaseUrl != null && !appBaseUrl.isBlank()) {
            return appBaseUrl.trim().replaceAll("/+$", "");
        }
        if (loginUrl != null && !loginUrl.isBlank()) {
            return loginUrl.trim().replaceAll("/login/?$", "").replaceAll("/+$", "");
        }
        return "";
    }

    public String resolveLoginUrl() {
        if (loginUrl != null && !loginUrl.isBlank()) {
            return loginUrl.trim();
        }
        if (appBaseUrl != null && !appBaseUrl.isBlank()) {
            String base = appBaseUrl.trim().replaceAll("/+$", "");
            return base + "/login";
        }
        return "";
    }

    private String resolveApprovalsUrl() {
        if (appBaseUrl != null && !appBaseUrl.isBlank()) {
            return appBaseUrl.trim().replaceAll("/+$", "") + "/users?tab=PENDING";
        }
        if (loginUrl != null && !loginUrl.isBlank()) {
            String base = loginUrl.trim().replaceAll("/login/?$", "").replaceAll("/+$", "");
            if (!base.isBlank()) return base + "/users?tab=PENDING";
        }
        return "";
    }
}
