package com.fleetops.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleetops.dto.EmailDispatchResult;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.BusinessRuleException;
import jakarta.annotation.PostConstruct;
import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
public class EmailService {

    public enum MailProvider {
        BREVO,
        RESEND,
        SENDGRID,
        SMTP,
        NONE
    }

    private static final String BREVO_ENDPOINT = "https://api.brevo.com/v3/smtp/email";
    private static final String RESEND_ENDPOINT = "https://api.resend.com/emails";
    private static final String SENDGRID_ENDPOINT = "https://api.sendgrid.com/v3/mail/send";
    private static final int SMTP_TIMEOUT_MS = 5000;

    private final EmailTemplateService emailTemplateService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Value("${fleetops.mail.enabled:true}")
    private boolean mailEnabled = true;

    @Value("${fleetops.mail.provider:auto}")
    private String mailProvider = "auto";

    @Value("${fleetops.mail.brevo.api-key:}")
    private String brevoApiKey = "";

    @Value("${fleetops.mail.resend.api-key:}")
    private String resendApiKey = "";

    @Value("${fleetops.mail.sendgrid.api-key:}")
    private String sendgridApiKey = "";

    @Value("${spring.mail.host:smtp.gmail.com}")
    private String mailHost = "smtp.gmail.com";

    @Value("${spring.mail.port:587}")
    private int mailPort = 587;

    @Value("${spring.mail.username:}")
    private String mailUsername = "";

    @Value("${spring.mail.password:}")
    private String mailPassword = "";

    @Value("${fleetops.mail.from:}")
    private String mailFrom = "";

    @Value("${fleetops.mail.smtp.ssl-enable:false}")
    private boolean smtpSslEnable = false;

    @Value("${fleetops.mail.smtp.starttls-enable:true}")
    private boolean smtpStarttlsEnable = true;

    @Value("${fleetops.app.base-url:}")
    private String appBaseUrl = "";

    @Value("${fleetops.app.login-url:}")
    private String loginUrl = "";

    @Value("${fleetops.auth.otp-expiry-minutes:5}")
    private int otpExpiryMinutes = 5;

    @Autowired
    public EmailService(EmailTemplateService emailTemplateService) {
        this.emailTemplateService = emailTemplateService != null ? emailTemplateService : new EmailTemplateService();
    }

    public EmailService() {
        this(new EmailTemplateService());
    }

    @PostConstruct
    void logConfigurationSummary() {
        MailProvider active = resolveActiveProvider();
        if (!mailEnabled) {
            log.info("[FleetOps Email Service] Email delivery is explicitly disabled (FLEETOPS_MAIL_ENABLED=false).");
        } else if (active == MailProvider.NONE) {
            log.warn("[FleetOps Email Service] No active email delivery credentials configured. "
                    + "Configure BREVO_API_KEY / RESEND_API_KEY / SENDGRID_API_KEY (recommended for Render) "
                    + "or SPRING_MAIL_USERNAME + SPRING_MAIL_PASSWORD (for SMTP).");
        } else if (active == MailProvider.SMTP) {
            log.info("[FleetOps Email Service] Active email provider: SMTP (host={}, port={}, fromConfigured={}). "
                    + "Note: Render Free Web Services block outbound SMTP ports 25/465/587.",
                    safeTrim(mailHost, "smtp.gmail.com"), mailPort, !resolveFromAddress().isBlank());
        } else {
            log.info("[FleetOps Email Service] Active email provider: {} via HTTPS port 443 (fromConfigured={}).",
                    active.name(), !resolveFromAddress().isBlank());
        }
    }

    void setHttpClientForTesting(HttpClient httpClient) {
        if (httpClient != null) {
            this.httpClient = httpClient;
        }
    }

    public MailProvider resolveActiveProvider() {
        if (!mailEnabled) {
            return MailProvider.NONE;
        }
        String mode = mailProvider != null ? mailProvider.trim().toLowerCase(Locale.ROOT) : "auto";
        String from = resolveFromAddress();
        boolean hasFrom = !from.isBlank();

        boolean hasBrevo = !safeTrim(brevoApiKey, "").isBlank() && hasFrom;
        boolean hasResend = !safeTrim(resendApiKey, "").isBlank() && hasFrom;
        boolean hasSendgrid = !safeTrim(sendgridApiKey, "").isBlank() && hasFrom;
        boolean hasSmtp = hasSmtpCredentials();

        return switch (mode) {
            case "brevo" -> hasBrevo ? MailProvider.BREVO : MailProvider.NONE;
            case "resend" -> hasResend ? MailProvider.RESEND : MailProvider.NONE;
            case "sendgrid" -> hasSendgrid ? MailProvider.SENDGRID : MailProvider.NONE;
            case "smtp" -> hasSmtp ? MailProvider.SMTP : MailProvider.NONE;
            default -> {
                if (hasBrevo) yield MailProvider.BREVO;
                if (hasResend) yield MailProvider.RESEND;
                if (hasSendgrid) yield MailProvider.SENDGRID;
                if (hasSmtp) yield MailProvider.SMTP;
                yield MailProvider.NONE;
            }
        };
    }

    public boolean isConfigured() {
        return resolveActiveProvider() != MailProvider.NONE;
    }

    private boolean hasSmtpCredentials() {
        String cleanUsername = safeTrim(mailUsername, "");
        String cleanPassword = mailPassword != null ? mailPassword.replaceAll("\\s+", "") : "";
        return !cleanUsername.isBlank() && !cleanPassword.isBlank();
    }

    private String resolveFromAddress() {
        String from = safeTrim(mailFrom, "");
        if (!from.isBlank()) {
            return extractEmailAddress(from);
        }
        return extractEmailAddress(safeTrim(mailUsername, ""));
    }

    private String extractEmailAddress(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        int lt = raw.indexOf('<');
        int gt = raw.indexOf('>');
        if (lt >= 0 && gt > lt) {
            return raw.substring(lt + 1, gt).trim();
        }
        return raw.trim();
    }

    /**
     * Sends a real OTP verification email to the user via the active provider.
     * If email delivery is not configured or fails, throws BusinessRuleException.
     * Never logs or exposes the OTP code or credentials anywhere.
     */
    public void sendOtpEmail(String toEmail, String otp) {
        if (!isConfigured()) {
            log.error("[FleetOps Email Service] Email delivery is disabled or credentials are not configured in environment.");
            throw new BusinessRuleException("Unable to send the verification email right now. Please try again later.");
        }

        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildOtpEmail(otp, otpExpiryMinutes);

        try {
            dispatchMultipartEmail(toEmail, "FleetOps Security Team", rendered);
            log.info("[FleetOps Email Service] Password reset verification email dispatched via {}.", resolveActiveProvider());
        } catch (Exception e) {
            logDeliveryFailure("password reset OTP email", e);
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
            log.warn("[FleetOps Email Service] Email provider not configured or disabled; skipping welcome email for role {}.",
                    user.getRole());
            return EmailDispatchResult.unavailable();
        }

        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildWelcomeEmail(user, resolveLoginUrl());

        try {
            dispatchMultipartEmail(user.getEmail(), "FleetOps Security & Support Team", rendered);
            log.info("[FleetOps Email Service] Registration welcome email dispatched for user ID {} ({}) via {}.",
                    user.getId(), user.getRole(), resolveActiveProvider());
            return EmailDispatchResult.sent();
        } catch (Exception e) {
            logDeliveryFailure("welcome email for user ID " + user.getId(), e);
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
            log.warn("[FleetOps Email Service] Email delivery unavailable; skipping registration pending email for user ID {}.",
                    user.getId());
            return EmailDispatchResult.unavailable();
        }
        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildRegistrationPendingEmail(user);
        try {
            dispatchMultipartEmail(user.getEmail(), "FleetOps Administration Team", rendered);
            log.info("[FleetOps Email Service] Registration pending-approval email sent for user ID {} ({}) via {}.",
                    user.getId(), user.getRole(), resolveActiveProvider());
            return EmailDispatchResult.sent();
        } catch (Exception e) {
            logDeliveryFailure("registration pending email for user ID " + user.getId(), e);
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
            log.warn("[FleetOps Email Service] Email delivery unavailable; skipping approval email for user ID {}.", user.getId());
            return EmailDispatchResult.unavailable();
        }
        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildAccountApprovedEmail(user, resolveLoginUrl());
        try {
            dispatchMultipartEmail(user.getEmail(), "FleetOps Administration Team", rendered);
            log.info("[FleetOps Email Service] Account approval email sent for user ID {} ({}) via {}.",
                    user.getId(), user.getRole(), resolveActiveProvider());
            return EmailDispatchResult.sent();
        } catch (Exception e) {
            logDeliveryFailure("account approval email for user ID " + user.getId(), e);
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
            log.warn("[FleetOps Email Service] Email delivery unavailable; skipping rejection email for user ID {}.", user.getId());
            return EmailDispatchResult.unavailable();
        }
        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildAccountRejectedEmail(user, reason);
        try {
            dispatchMultipartEmail(user.getEmail(), "FleetOps Administration Team", rendered);
            log.info("[FleetOps Email Service] Account rejection email sent for user ID {} ({}) via {}.",
                    user.getId(), user.getRole(), resolveActiveProvider());
            return EmailDispatchResult.sent();
        } catch (Exception e) {
            logDeliveryFailure("account rejection email for user ID " + user.getId(), e);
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
            dispatchMultipartEmail(adminEmail, "FleetOps Registration Monitor", rendered);
            log.info("[FleetOps Email Service] Admin alert email dispatched for new user ID {} via {}.",
                    newUser.getId(), resolveActiveProvider());
        } catch (Exception e) {
            logDeliveryFailure("admin registration alert for user ID " + newUser.getId(), e);
        }
    }

    public void sendTwoFactorOtpEmail(String toEmail, String otp, String purposeLabel) {
        if (!isConfigured()) {
            log.error("[FleetOps Email Service] Email delivery is disabled or credentials are not configured.");
            throw new BusinessRuleException("Email delivery is not configured on the server.");
        }
        EmailTemplateService.RenderedEmail rendered =
                emailTemplateService.buildTwoFactorOtpEmail(otp, otpExpiryMinutes, purposeLabel);
        try {
            dispatchMultipartEmail(toEmail, "FleetOps Security Team", rendered);
            log.info("[FleetOps Email Service] Two-factor OTP verification email dispatched via {}.", resolveActiveProvider());
        } catch (Exception e) {
            logDeliveryFailure("two-factor OTP email", e);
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
            dispatchMultipartEmail(toEmail, "FleetOps Security Alerts", rendered);
            log.info("[FleetOps Email Service] Security alert email dispatched ({}) via {}.", eventTitle, resolveActiveProvider());
        } catch (Exception e) {
            logDeliveryFailure("security alert email (" + eventTitle + ")", e);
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
            log.warn("[FleetOps Email Service] Email delivery unavailable; skipping admin invitation email to {}.", toEmail);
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
            dispatchMultipartEmail(toEmail, "FleetOps Access Governance", rendered);
            log.info("[FleetOps Email Service] Admin invitation email dispatched to {} ({}) via {}.",
                    toEmail, role, resolveActiveProvider());
            return EmailDispatchResult.sent();
        } catch (Exception e) {
            logDeliveryFailure("admin invitation email to " + toEmail, e);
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

    private void dispatchMultipartEmail(
            String toEmail,
            String senderDisplayName,
            EmailTemplateService.RenderedEmail rendered
    ) throws Exception {
        MailProvider provider = resolveActiveProvider();
        switch (provider) {
            case BREVO -> sendViaBrevo(toEmail, senderDisplayName, rendered);
            case RESEND -> sendViaResend(toEmail, senderDisplayName, rendered);
            case SENDGRID -> sendViaSendGrid(toEmail, senderDisplayName, rendered);
            case SMTP -> sendViaSmtp(toEmail, senderDisplayName, rendered);
            case NONE -> throw new IllegalStateException("No configured email delivery provider is available.");
        }
    }

    private void sendViaBrevo(
            String toEmail,
            String senderDisplayName,
            EmailTemplateService.RenderedEmail rendered
    ) throws Exception {
        String fromEmail = resolveFromAddress();
        if (fromEmail.isBlank()) {
            throw new IllegalStateException("Sender email (SPRING_MAIL_FROM / MAIL_FROM) is required for Brevo.");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sender", Map.of("name", senderDisplayName, "email", fromEmail));
        payload.put("to", List.of(Map.of("email", toEmail.trim())));
        payload.put("subject", rendered.subject());
        payload.put("htmlContent", rendered.htmlBody());
        payload.put("textContent", rendered.textBody());

        postJsonEmailApi("Brevo", BREVO_ENDPOINT, Map.of("api-key", safeTrim(brevoApiKey, "")), payload);
    }

    private void sendViaResend(
            String toEmail,
            String senderDisplayName,
            EmailTemplateService.RenderedEmail rendered
    ) throws Exception {
        String fromEmail = resolveFromAddress();
        if (fromEmail.isBlank()) {
            throw new IllegalStateException("Sender email (SPRING_MAIL_FROM / MAIL_FROM) is required for Resend.");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("from", senderDisplayName + " <" + fromEmail + ">");
        payload.put("to", List.of(toEmail.trim()));
        payload.put("subject", rendered.subject());
        payload.put("html", rendered.htmlBody());
        payload.put("text", rendered.textBody());

        postJsonEmailApi("Resend", RESEND_ENDPOINT, Map.of("Authorization", "Bearer " + safeTrim(resendApiKey, "")), payload);
    }

    private void sendViaSendGrid(
            String toEmail,
            String senderDisplayName,
            EmailTemplateService.RenderedEmail rendered
    ) throws Exception {
        String fromEmail = resolveFromAddress();
        if (fromEmail.isBlank()) {
            throw new IllegalStateException("Sender email (SPRING_MAIL_FROM / MAIL_FROM) is required for SendGrid.");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("personalizations", List.of(Map.of("to", List.of(Map.of("email", toEmail.trim())))));
        payload.put("from", Map.of("email", fromEmail, "name", senderDisplayName));
        payload.put("subject", rendered.subject());
        payload.put("content", List.of(
                Map.of("type", "text/plain", "value", rendered.textBody()),
                Map.of("type", "text/html", "value", rendered.htmlBody())
        ));

        postJsonEmailApi("SendGrid", SENDGRID_ENDPOINT, Map.of("Authorization", "Bearer " + safeTrim(sendgridApiKey, "")), payload);
    }

    private void postJsonEmailApi(
            String providerLabel,
            String endpoint,
            Map<String, String> authHeaders,
            Map<String, Object> payload
    ) throws Exception {
        String json = objectMapper.writeValueAsString(payload);
        HttpRequest.Builder reqBuilder = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));

        if (authHeaders != null) {
            authHeaders.forEach(reqBuilder::header);
        }

        HttpResponse<String> response = httpClient.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            String snippet = response.body() != null
                    ? response.body().replaceAll("\\s+", " ").trim()
                    : "";
            if (snippet.length() > 240) {
                snippet = snippet.substring(0, 240) + "...";
            }
            throw new IllegalStateException(
                    providerLabel + " API rejected email delivery with HTTP " + response.statusCode()
                            + (snippet.isEmpty() ? "" : ": " + snippet)
            );
        }
    }

    private void sendViaSmtp(
            String toEmail,
            String senderDisplayName,
            EmailTemplateService.RenderedEmail rendered
    ) throws Exception {
        String cleanUsername = safeTrim(mailUsername, "");
        String cleanPassword = mailPassword != null ? mailPassword.replaceAll("\\s+", "") : "";
        String host = safeTrim(mailHost, "smtp.gmail.com");
        int port = mailPort > 0 ? mailPort : 587;
        boolean useSsl = smtpSslEnable || port == 465;

        Properties props = new Properties();
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", String.valueOf(port));
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
        props.put("mail.smtp.connectiontimeout", String.valueOf(SMTP_TIMEOUT_MS));
        props.put("mail.smtp.timeout", String.valueOf(SMTP_TIMEOUT_MS));
        props.put("mail.smtp.writetimeout", String.valueOf(SMTP_TIMEOUT_MS));

        if (useSsl) {
            props.put("mail.smtp.ssl.enable", "true");
            props.put("mail.smtp.socketFactory.port", String.valueOf(port));
            props.put("mail.smtp.socketFactory.class", "javax.net.ssl.SSLSocketFactory");
        } else if (smtpStarttlsEnable) {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
        }

        Session session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(cleanUsername, cleanPassword);
            }
        });

        String fromAddress = resolveFromAddress();
        if (fromAddress.isBlank()) {
            fromAddress = cleanUsername;
        }

        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(fromAddress, senderDisplayName));
        message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(toEmail));
        message.setSubject(rendered.subject(), "UTF-8");

        MimeMultipart multipart = new MimeMultipart("alternative");

        MimeBodyPart textPart = new MimeBodyPart();
        textPart.setText(rendered.textBody(), "UTF-8", "plain");
        multipart.addBodyPart(textPart);

        MimeBodyPart htmlPart = new MimeBodyPart();
        htmlPart.setContent(rendered.htmlBody(), "text/html; charset=UTF-8");
        multipart.addBodyPart(htmlPart);

        message.setContent(multipart);
        Transport.send(message);
    }

    private void logDeliveryFailure(String operation, Exception e) {
        MailProvider provider = resolveActiveProvider();
        boolean isTimeoutOrBlocked = hasCause(e, SocketTimeoutException.class) || hasCause(e, ConnectException.class);
        if (provider == MailProvider.SMTP && isTimeoutOrBlocked) {
            log.error("[FleetOps Email Service] SMTP connection to {}:{} failed/timed out while sending {} ({}: {}). "
                    + "If deployed on Render Free Tier, outbound SMTP ports 25/465/587 are blocked; configure BREVO_API_KEY, "
                    + "RESEND_API_KEY, or SENDGRID_API_KEY to send over HTTPS port 443.",
                    safeTrim(mailHost, "smtp.gmail.com"), mailPort, operation,
                    e.getClass().getSimpleName(), sanitizeErrorMessage(e.getMessage()));
        } else {
            log.error("[FleetOps Email Service] Failed sending {} via {} ({}: {}).",
                    operation, provider, e.getClass().getSimpleName(), sanitizeErrorMessage(e.getMessage()));
        }
    }

    private boolean hasCause(Throwable t, Class<? extends Throwable> target) {
        Throwable curr = t;
        int depth = 0;
        while (curr != null && depth++ < 10) {
            if (target.isInstance(curr)) {
                return true;
            }
            curr = curr.getCause();
        }
        return false;
    }

    private String sanitizeErrorMessage(String msg) {
        if (msg == null || msg.isBlank()) {
            return "no detail";
        }
        return msg.replaceAll("(?i)(api[-_]?key|password|secret|bearer)\\s*[:=]?\\s*\\S+", "$1=[REDACTED]");
    }

    private String safeTrim(String val, String fallback) {
        return (val != null && !val.isBlank()) ? val.trim() : fallback;
    }
}
