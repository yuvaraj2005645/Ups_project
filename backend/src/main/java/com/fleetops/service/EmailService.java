package com.fleetops.service;

import com.fleetops.dto.EmailDispatchResult;
import com.fleetops.dto.UserDTO;
import com.fleetops.exception.BusinessRuleException;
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

import java.util.Properties;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
public class EmailService {

    private final EmailTemplateService emailTemplateService;

    @Value("${fleetops.mail.enabled:true}")
    private boolean mailEnabled = true;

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

    public boolean isConfigured() {
        if (!mailEnabled) {
            return false;
        }
        String cleanUsername = mailUsername != null ? mailUsername.trim() : "";
        String cleanPassword = mailPassword != null ? mailPassword.replaceAll("\\s+", "") : "";
        return !cleanUsername.isBlank() && !cleanPassword.isBlank();
    }

    /**
     * Sends a real OTP verification email to the user via configured SMTP.
     * If SMTP is not configured or sending fails, throws BusinessRuleException.
     * Never logs or exposes the OTP code anywhere.
     */
    public void sendOtpEmail(String toEmail, String otp) {
        if (!isConfigured()) {
            log.error("[FleetOps Email Service] SMTP is disabled or credentials are not configured in environment.");
            throw new BusinessRuleException("Unable to send the verification email right now. Please try again later.");
        }

        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildOtpEmail(otp, otpExpiryMinutes);

        try {
            dispatchMultipartEmail(toEmail, "FleetOps Security Team", rendered);
            log.info("[FleetOps Email Service] Password reset verification email successfully dispatched.");
        } catch (Exception e) {
            log.error("[FleetOps Email Service] OTP SMTP dispatch error: {}", e.getMessage());
            throw new BusinessRuleException("Unable to send the verification email right now. Please try again later.");
        }
    }

    /**
     * Sends a role-aware registration confirmation welcome email asynchronously
     * so registration HTTP response is never blocked unnecessarily.
     */
    @Async("emailTaskExecutor")
    public CompletableFuture<EmailDispatchResult> sendWelcomeEmailAsync(UserDTO user) {
        return CompletableFuture.completedFuture(sendWelcomeEmail(user));
    }

    /**
     * Sends a role-aware registration confirmation welcome email to a newly registered user.
     * Gracefully catches any delivery error so account creation is never rolled back.
     */
    public EmailDispatchResult sendWelcomeEmail(UserDTO user) {
        if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
            log.warn("[FleetOps Email Service] Skipping welcome email: recipient email is missing.");
            return EmailDispatchResult.failed();
        }

        if (!isConfigured()) {
            log.warn("[FleetOps Email Service] SMTP is not configured or disabled; skipping welcome email for role {}.",
                    user.getRole());
            return EmailDispatchResult.unavailable();
        }

        EmailTemplateService.RenderedEmail rendered = emailTemplateService.buildWelcomeEmail(user, loginUrl);

        try {
            dispatchMultipartEmail(user.getEmail(), "FleetOps Security & Support Team", rendered);
            log.info("[FleetOps Email Service] Registration welcome email dispatched for user ID {} ({}).",
                    user.getId(), user.getRole());
            return EmailDispatchResult.sent();
        } catch (Exception e) {
            log.error("[FleetOps Email Service] Failed to dispatch welcome email for user ID {}: {}",
                    user.getId(), e.getMessage());
            return EmailDispatchResult.failed();
        }
    }

    private void dispatchMultipartEmail(
            String toEmail,
            String senderDisplayName,
            EmailTemplateService.RenderedEmail rendered
    ) throws Exception {
        String cleanUsername = mailUsername != null ? mailUsername.trim() : "";
        String cleanPassword = mailPassword != null ? mailPassword.replaceAll("\\s+", "") : "";
        String host = mailHost != null && !mailHost.isBlank() ? mailHost.trim() : "smtp.gmail.com";
        int port = mailPort > 0 ? mailPort : 587;

        Properties props = new Properties();
        props.put("mail.smtp.host", host);
        props.put("mail.smtp.port", String.valueOf(port));
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.starttls.required", "true");
        props.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
        props.put("mail.smtp.connectiontimeout", "7000");
        props.put("mail.smtp.timeout", "7000");
        props.put("mail.smtp.writetimeout", "7000");

        Session session = Session.getInstance(props, new Authenticator() {
            @Override
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(cleanUsername, cleanPassword);
            }
        });

        String fromAddress = mailFrom != null && !mailFrom.isBlank() ? mailFrom.trim() : cleanUsername;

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
}
