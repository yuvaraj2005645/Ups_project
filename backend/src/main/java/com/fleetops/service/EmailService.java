package com.fleetops.service;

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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Properties;

@Slf4j
@Service
public class EmailService {

    @Value("${spring.mail.host:smtp.gmail.com}")
    private String mailHost;

    @Value("${spring.mail.port:587}")
    private int mailPort;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Value("${fleetops.mail.from:}")
    private String mailFrom;

    /**
     * Sends a real OTP verification email to the user via Gmail SMTP.
     * If SMTP is not configured or sending fails, throws BusinessRuleException.
     * Never logs or exposes the OTP code anywhere.
     */
    public void sendOtpEmail(String toEmail, String otp) {
        String cleanUsername = mailUsername != null ? mailUsername.trim() : "";
        String cleanPassword = mailPassword != null ? mailPassword.replaceAll("\\s+", "") : "";

        if (cleanUsername.isBlank() || cleanPassword.isBlank()) {
            log.error("[FleetOps Email Service] Gmail SMTP username or password is not configured in environment.");
            throw new BusinessRuleException("Unable to send the verification email right now. Please try again later.");
        }

        String subject = "FleetOps – Password Reset Verification Code";
        String htmlBody = buildOtpHtmlBody(otp);
        String textBody = "Hello,\n\n"
                + "We received a request to reset your FleetOps account password.\n\n"
                + "Your verification code is:\n\n"
                + otp + "\n\n"
                + "This code is valid for 5 minutes.\n\n"
                + "If you did not request this password reset, please ignore this email. Your password will not change unless the verification process is completed.\n\n"
                + "For your security, do not share this code with anyone.\n\n"
                + "Regards,\n"
                + "FleetOps Security Team";

        try {
            Properties props = new Properties();
            props.put("mail.smtp.host", mailHost != null && !mailHost.isBlank() ? mailHost.trim() : "smtp.gmail.com");
            props.put("mail.smtp.port", String.valueOf(mailPort > 0 ? mailPort : 587));
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
            props.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
            props.put("mail.smtp.connectiontimeout", "7000"); // 7s connection timeout
            props.put("mail.smtp.timeout", "7000");           // 7s read timeout
            props.put("mail.smtp.writetimeout", "7000");      // 7s write timeout

            Session session = Session.getInstance(props, new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    return new PasswordAuthentication(cleanUsername, cleanPassword);
                }
            });

            String fromAddress = mailFrom != null && !mailFrom.isBlank() ? mailFrom.trim() : cleanUsername;

            MimeMessage message = new MimeMessage(session);
            message.setFrom(new InternetAddress(fromAddress, "FleetOps Security Team"));
            message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(toEmail));
            message.setSubject(subject, "UTF-8");

            MimeMultipart multipart = new MimeMultipart("alternative");

            MimeBodyPart textPart = new MimeBodyPart();
            textPart.setText(textBody, "UTF-8", "plain");
            multipart.addBodyPart(textPart);

            MimeBodyPart htmlPart = new MimeBodyPart();
            htmlPart.setContent(htmlBody, "text/html; charset=UTF-8");
            multipart.addBodyPart(htmlPart);

            message.setContent(multipart);

            Transport.send(message);
            log.info("[FleetOps Email Service] Password reset verification email successfully dispatched.");
        } catch (Exception e) {
            log.error("[FleetOps Email Service] SMTP dispatch error: {}", e.getMessage());
            throw new BusinessRuleException("Unable to send the verification email right now. Please try again later.");
        }
    }

    private String buildOtpHtmlBody(String otp) {
        return "<!DOCTYPE html>"
                + "<html><head><meta charset='UTF-8'>"
                + "<style>"
                + "body { font-family: 'Inter', -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; background-color: #F8FAFC; margin: 0; padding: 24px; color: #1E293B; }"
                + ".container { max-width: 520px; margin: 0 auto; background: #FFFFFF; border-radius: 16px; border: 1px solid #E2E8F0; overflow: hidden; box-shadow: 0 10px 25px rgba(0,0,0,0.05); }"
                + ".header { background: linear-gradient(135deg, #1E3A8A 0%, #2563EB 100%); padding: 32px 24px; text-align: center; color: #FFFFFF; }"
                + ".logo { font-size: 24px; font-weight: 800; letter-spacing: -0.5px; margin-bottom: 4px; }"
                + ".subtitle { font-size: 12px; letter-spacing: 2px; text-transform: uppercase; color: #93C5FD; font-weight: 600; }"
                + ".content { padding: 32px 28px; }"
                + ".greeting { font-size: 15px; font-weight: 600; margin-bottom: 12px; color: #0F172A; }"
                + ".desc { font-size: 14px; line-height: 1.6; color: #475569; margin-bottom: 24px; }"
                + ".otp-container { background: #EFF6FF; border: 2px dashed #3B82F6; border-radius: 12px; padding: 20px; text-align: center; margin-bottom: 24px; }"
                + ".otp-label { font-size: 11px; font-weight: 700; text-transform: uppercase; letter-spacing: 1.5px; color: #2563EB; margin-bottom: 8px; }"
                + ".otp-code { font-size: 36px; font-weight: 800; letter-spacing: 8px; color: #1D4ED8; font-family: monospace; }"
                + ".expiry-box { background: #FEF3C7; border: 1px solid #FDE68A; border-radius: 8px; padding: 10px 16px; margin-bottom: 20px; font-size: 13px; color: #92400E; font-weight: 500; text-align: center; }"
                + ".warning-box { background: #FFF1F2; border-left: 4px solid #E11D48; border-radius: 4px; padding: 12px 16px; margin-bottom: 24px; font-size: 12px; color: #9F1239; line-height: 1.5; }"
                + ".footer { background: #F1F5F9; padding: 20px 24px; text-align: center; font-size: 11px; color: #64748B; border-top: 1px solid #E2E8F0; }"
                + "</style></head><body>"
                + "<div class='container'>"
                + "  <div class='header'>"
                + "    <div class='logo'>FleetOps</div>"
                + "    <div class='subtitle'>Enterprise Logistics Security</div>"
                + "  </div>"
                + "  <div class='content'>"
                + "    <div class='greeting'>Hello,</div>"
                + "    <div class='desc'>We received a request to reset your FleetOps account password.</div>"
                + "    <div class='desc' style='margin-bottom: 8px;'>Your verification code is:</div>"
                + "    <div class='otp-container'>"
                + "      <div class='otp-code'>" + otp + "</div>"
                + "    </div>"
                + "    <div class='expiry-box'>⏱️ This code is valid for <strong>5 minutes</strong>.</div>"
                + "    <div class='desc' style='font-size: 13px; color: #64748B;'>If you did not request this password reset, please ignore this email. Your password will not change unless the verification process is completed.</div>"
                + "    <div class='warning-box'><strong>For your security, do not share this code with anyone.</strong></div>"
                + "    <div class='desc' style='margin-bottom: 0;'>Regards,<br><strong>FleetOps Security Team</strong></div>"
                + "  </div>"
                + "  <div class='footer'>© " + java.time.Year.now().getValue() + " FleetOps Logistics Systems. All rights reserved.</div>"
                + "</div>"
                + "</body></html>";
    }
}
