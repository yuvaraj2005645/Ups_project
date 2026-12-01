package com.fleetops.service;

import com.fleetops.dto.UserDTO;
import com.fleetops.model.Role;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Generates consistent, email-client-compatible (Gmail, Outlook, Apple Mail, Mobile)
 * enterprise HTML and plain-text templates for FleetOps transactional communications.
 */
@Service
public class EmailTemplateService {

    public static final String OTP_SUBJECT = "Your FleetOps Security Verification Code";
    public static final String WELCOME_SUBJECT = "Welcome to FleetOps – Your Account Has Been Successfully Created!";

    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("MMMM d, yyyy 'at' hh:mm a", Locale.ENGLISH);

    public record RenderedEmail(String subject, String htmlBody, String textBody) {}

    /**
     * Email Template One – Password Reset Verification (OTP).
     */
    public RenderedEmail buildOtpEmail(String otp, int expiryMinutes) {
        String safeOtp = escapeHtml(otp != null ? otp.trim() : "");
        int validMinutes = expiryMinutes > 0 ? expiryMinutes : 5;
        int currentYear = Year.now().getValue();

        String preheader = "Use verification code " + safeOtp + " to reset your FleetOps password. Valid for "
                + validMinutes + " minutes.";

        StringBuilder content = new StringBuilder();

        // Security badge pill
        content.append("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%">
                  <tr>
                    <td align="left" style="padding-bottom:16px;">
                      <span style="display:inline-block;background-color:#EFF6FF;border:1px solid #BFDBFE;border-radius:999px;padding:6px 14px;font-size:11px;font-weight:700;letter-spacing:0.08em;text-transform:uppercase;color:#2563EB;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        &#128274; Identity Verification
                      </span>
                    </td>
                  </tr>
                </table>
                """);

        // Title & description
        content.append("""
                <h1 style="margin:0 0 12px 0;font-size:24px;line-height:1.3;font-weight:700;color:#172554;letter-spacing:-0.02em;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                  Secure Your FleetOps Account
                </h1>
                <p style="margin:0 0 24px 0;font-size:15px;line-height:1.65;color:#64748B;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                  We received a request to reset the password associated with your FleetOps account. Enter the one-time verification code below to verify your identity and continue.
                </p>
                """);

        // Verification code container
        content.append(String.format("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:22px;">
                  <tr>
                    <td align="center" style="background-color:#EFF6FF;border:1px solid #BFDBFE;border-radius:14px;padding:28px 20px;">
                      <div style="font-size:11px;font-weight:700;text-transform:uppercase;letter-spacing:0.16em;color:#2563EB;margin-bottom:12px;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        One-Time Verification Code
                      </div>
                      <table role="presentation" cellspacing="0" cellpadding="0" border="0" align="center">
                        <tr>
                          <td align="center" style="background-color:#FFFFFF;border:1px solid #DBEAFE;border-radius:10px;padding:16px 28px;box-shadow:0 2px 8px rgba(20,43,92,0.06);">
                            <span class="otp-digits" style="font-family:'SFMono-Regular',Consolas,'Liberation Mono',Menlo,Courier,monospace;font-size:36px;font-weight:800;letter-spacing:10px;color:#142B5C;line-height:1.2;display:inline-block;padding-left:10px;">%s</span>
                          </td>
                        </tr>
                      </table>
                      <div style="margin-top:14px;font-size:12px;color:#64748B;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        Single-use security code &bull; Do not forward this message
                      </div>
                    </td>
                  </tr>
                </table>
                """, safeOtp));

        // Expiration callout (Warning Amber accent)
        content.append(String.format("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:20px;">
                  <tr>
                    <td style="background-color:#FFFBEB;border:1px solid #FDE68A;border-left:4px solid #F59E0B;border-radius:10px;padding:14px 16px;">
                      <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%">
                        <tr>
                          <td width="28" valign="top" style="font-size:16px;line-height:1.4;color:#D97706;">&#9201;</td>
                          <td valign="top" style="font-size:13px;line-height:1.55;color:#92400E;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            <strong>Time-Sensitive Code:</strong> This verification code expires in <strong>%d minutes</strong>. After expiration, you will need to request a new code from the password reset screen.
                          </td>
                        </tr>
                      </table>
                    </td>
                  </tr>
                </table>
                """, validMinutes));

        // Security warning & ignore explanation
        content.append("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%" style="margin-bottom:24px;">
                  <tr>
                    <td style="background-color:#F8FAFC;border:1px solid #E2E8F0;border-left:4px solid #142B5C;border-radius:10px;padding:16px 18px;">
                      <div style="font-size:13px;font-weight:700;color:#172554;margin-bottom:6px;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        &#128737; Security Notice
                      </div>
                      <p style="margin:0 0 8px 0;font-size:13px;line-height:1.6;color:#475569;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        <strong>Never share this verification code with anyone.</strong> FleetOps staff and support representatives will never ask you for your verification code or password.
                      </p>
                      <p style="margin:0;font-size:13px;line-height:1.6;color:#64748B;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        If you did not request a password reset, you can safely ignore this email. Your account remains secure and your password will not change unless this verification process is completed.
                      </p>
                    </td>
                  </tr>
                </table>
                """);

        // Signature
        content.append("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%">
                  <tr>
                    <td style="padding-top:8px;border-top:1px solid #E2E8F0;">
                      <p style="margin:14px 0 2px 0;font-size:14px;color:#64748B;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        Regards,
                      </p>
                      <p style="margin:0;font-size:15px;font-weight:700;color:#172554;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        FleetOps Security Team
                      </p>
                    </td>
                  </tr>
                </table>
                """);

        String htmlBody = wrapWithFleetOpsLayout(
                "Enterprise Logistics Security",
                preheader,
                content.toString(),
                "FleetOps – Enterprise Logistics Management",
                currentYear
        );

        String textBody = "FleetOps – Enterprise Logistics Security\n"
                + "============================================\n\n"
                + "Secure Your FleetOps Account\n\n"
                + "We received a request to reset the password associated with your FleetOps account.\n\n"
                + "Your FleetOps Security Verification Code:\n"
                + otp + "\n\n"
                + "This code expires in " + validMinutes + " minutes.\n\n"
                + "Security Notice:\n"
                + "- Never share this verification code with anyone.\n"
                + "- If you did not request a password reset, please ignore this email. Your password will not change unless the verification process is completed.\n\n"
                + "Regards,\n"
                + "FleetOps Security Team\n\n"
                + "FleetOps – Enterprise Logistics Management\n"
                + "© " + currentYear + " FleetOps. All rights reserved.";

        return new RenderedEmail(OTP_SUBJECT, htmlBody, textBody);
    }

    /**
     * Email Template Two – Successful Registration Welcome Email.
     */
    public RenderedEmail buildWelcomeEmail(UserDTO user, String loginUrl) {
        String rawName = user != null && user.getName() != null && !user.getName().isBlank()
                ? user.getName().trim() : "Team Member";
        String rawEmail = user != null && user.getEmail() != null ? user.getEmail().trim() : "";
        Role role = user != null && user.getRole() != null ? user.getRole() : Role.DRIVER;
        LocalDateTime created = user != null && user.getCreatedAt() != null
                ? user.getCreatedAt() : LocalDateTime.now();
        boolean isActive = user == null || user.isActive();

        String safeName = escapeHtml(rawName);
        String safeEmail = escapeHtml(rawEmail);
        String roleDisplay = formatRoleDisplay(role);
        String safeRoleDisplay = escapeHtml(roleDisplay);
        String roleSummary = buildRoleSpecificSummary(role);
        String safeRoleSummary = escapeHtml(roleSummary);
        String registrationDate = DATE_FORMATTER.format(created);
        String safeRegistrationDate = escapeHtml(registrationDate);
        String accountStatus = isActive ? "Active" : "Pending Activation";
        String rawLoginUrl = loginUrl != null ? loginUrl.trim() : "";
        boolean hasLoginUrl = !rawLoginUrl.isBlank();
        String safeLoginUrl = escapeHtml(rawLoginUrl);
        int currentYear = Year.now().getValue();

        String preheader = "Welcome to FleetOps, " + rawName + "! Your " + role.name()
                + " account has been created and is ready to use.";

        StringBuilder content = new StringBuilder();

        // Hero section with email-safe checkmark badge
        content.append("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%">
                  <tr>
                    <td align="center" style="padding-bottom:18px;">
                      <table role="presentation" cellspacing="0" cellpadding="0" border="0" align="center">
                        <tr>
                          <td align="center" valign="middle" style="width:68px;height:68px;border-radius:34px;background-color:#ECFDF5;border:2px solid #A7F3D0;">
                            <table role="presentation" cellspacing="0" cellpadding="0" border="0" align="center">
                              <tr>
                                <td align="center" valign="middle" style="width:46px;height:46px;border-radius:23px;background-color:#059669;color:#FFFFFF;font-size:24px;font-weight:700;line-height:46px;font-family:'Segoe UI',Arial,sans-serif;">
                                  &#10003;
                                </td>
                              </tr>
                            </table>
                          </td>
                        </tr>
                      </table>
                    </td>
                  </tr>
                  <tr>
                    <td align="center" style="padding-bottom:6px;">
                      <h1 style="margin:0;font-size:26px;line-height:1.25;font-weight:800;color:#172554;letter-spacing:-0.02em;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        Welcome to FleetOps!
                      </h1>
                    </td>
                  </tr>
                  <tr>
                    <td align="center" style="padding-bottom:24px;">
                      <p style="margin:0;font-size:15px;font-weight:600;color:#059669;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        Your account has been successfully created.
                      </p>
                    </td>
                  </tr>
                </table>
                """);

        // Personalized greeting & welcome message
        content.append(String.format("""
                <p style="margin:0 0 12px 0;font-size:16px;font-weight:700;color:#172554;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                  Hello, %s!
                </p>
                <p style="margin:0 0 14px 0;font-size:14px;line-height:1.65;color:#475569;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                  Thank you for joining FleetOps. Your account has been successfully registered, and you can now access the FleetOps platform using your registered credentials.
                </p>
                <p style="margin:0 0 24px 0;font-size:14px;line-height:1.65;color:#172554;background-color:#EFF6FF;border-left:4px solid #2563EB;border-radius:8px;padding:12px 16px;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                  %s
                </p>
                """, safeName, safeRoleSummary));

        // Account Information Card
        String statusBadgeBg = isActive ? "#ECFDF5" : "#FFFBEB";
        String statusBadgeBorder = isActive ? "#A7F3D0" : "#FDE68A";
        String statusBadgeColor = isActive ? "#059669" : "#D97706";

        content.append(String.format("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="background-color:#F8FAFF;border:1px solid #DBEAFE;border-radius:14px;overflow:hidden;margin-bottom:26px;">
                  <tr>
                    <td style="background-color:#EFF6FF;padding:12px 20px;border-bottom:1px solid #DBEAFE;">
                      <span style="font-size:11px;font-weight:700;text-transform:uppercase;letter-spacing:0.12em;color:#142B5C;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        Account Summary
                      </span>
                    </td>
                  </tr>
                  <tr>
                    <td style="padding:8px 20px 14px 20px;">
                      <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%">
                        <tr>
                          <td style="padding:10px 0;border-bottom:1px solid #E2E8F0;font-size:13px;color:#64748B;width:42%%;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            Full Name
                          </td>
                          <td align="right" style="padding:10px 0;border-bottom:1px solid #E2E8F0;font-size:13px;font-weight:700;color:#172554;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            %s
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:10px 0;border-bottom:1px solid #E2E8F0;font-size:13px;color:#64748B;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            Registered Email
                          </td>
                          <td align="right" style="padding:10px 0;border-bottom:1px solid #E2E8F0;font-size:13px;font-weight:600;color:#172554;word-break:break-all;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            %s
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:10px 0;border-bottom:1px solid #E2E8F0;font-size:13px;color:#64748B;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            Assigned Role
                          </td>
                          <td align="right" style="padding:10px 0;border-bottom:1px solid #E2E8F0;font-size:13px;font-weight:700;color:#2563EB;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            %s
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:10px 0;border-bottom:1px solid #E2E8F0;font-size:13px;color:#64748B;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            Registration Date
                          </td>
                          <td align="right" style="padding:10px 0;border-bottom:1px solid #E2E8F0;font-size:13px;font-weight:600;color:#172554;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            %s
                          </td>
                        </tr>
                        <tr>
                          <td style="padding:10px 0;font-size:13px;color:#64748B;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            Account Status
                          </td>
                          <td align="right" style="padding:10px 0;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            <span style="display:inline-block;background-color:%s;border:1px solid %s;color:%s;font-size:12px;font-weight:700;padding:3px 12px;border-radius:999px;">
                              &#9679; %s
                            </span>
                          </td>
                        </tr>
                      </table>
                    </td>
                  </tr>
                </table>
                """,
                safeName, safeEmail, safeRoleDisplay, safeRegistrationDate,
                statusBadgeBg, statusBadgeBorder, statusBadgeColor, escapeHtml(accountStatus)));

        // Bulletproof CTA Button (only shown when a hosted login URL is configured)
        if (hasLoginUrl) {
            content.append(String.format("""
                    <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:26px;">
                      <tr>
                        <td align="center">
                          <!--[if mso]>
                          <v:roundrect xmlns:v="urn:schemas-microsoft-com:vml" xmlns:w="urn:schemas-microsoft-com:office:word" href="%s" style="height:48px;v-text-anchor:middle;width:290px;" arcsize="20%%" strokecolor="#1D4ED8" fillcolor="#2563EB">
                            <w:anchorlock/>
                            <center style="color:#ffffff;font-family:'Segoe UI',Arial,sans-serif;font-size:15px;font-weight:bold;">
                              Access Your FleetOps Account &rarr;
                            </center>
                          </v:roundrect>
                          <![endif]-->
                          <!--[if !mso]><!-->
                          <a href="%s" target="_blank" style="display:inline-block;background-color:#2563EB;background-image:linear-gradient(135deg,#2563EB 0%%,#142B5C 100%%);color:#FFFFFF;text-decoration:none;font-size:15px;font-weight:700;padding:14px 32px;border-radius:10px;box-shadow:0 6px 18px rgba(37,99,235,0.28);font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            Access Your FleetOps Account &rarr;
                          </a>
                          <!--<![endif]-->
                          <div style="margin-top:10px;font-size:12px;color:#64748B;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                            Or open in your browser: <a href="%s" style="color:#2563EB;text-decoration:underline;word-break:break-all;">%s</a>
                          </div>
                        </td>
                      </tr>
                    </table>
                    """, safeLoginUrl, safeLoginUrl, safeLoginUrl, safeLoginUrl));
        }

        // Additional information
        content.append("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%" style="margin-bottom:18px;">
                  <tr>
                    <td style="background-color:#FFFFFF;border:1px solid #E2E8F0;border-radius:10px;padding:16px 18px;">
                      <div style="font-size:13px;font-weight:700;color:#172554;margin-bottom:6px;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        Getting Started with Your Role
                      </div>
                      <p style="margin:0 0 8px 0;font-size:13px;line-height:1.6;color:#475569;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        Your FleetOps account provides access to the features assigned to your role.
                      </p>
                      <p style="margin:0;font-size:13px;line-height:1.6;color:#64748B;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        Depending on your assigned permissions, you can manage logistics operations, coordinate shipments, monitor deliveries, or access your driver portal.
                      </p>
                    </td>
                  </tr>
                </table>
                """);

        // Security reminder
        content.append("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%" style="margin-bottom:22px;">
                  <tr>
                    <td style="background-color:#FFFBEB;border:1px solid #FDE68A;border-left:4px solid #F59E0B;border-radius:10px;padding:14px 16px;">
                      <div style="font-size:13px;font-weight:700;color:#92400E;margin-bottom:4px;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        &#128272; Account Security Reminder
                      </div>
                      <p style="margin:0;font-size:12.5px;line-height:1.55;color:#92400E;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        Your account credentials are private. Never share your password with anyone. FleetOps will never request your password through email.
                      </p>
                    </td>
                  </tr>
                </table>
                """);

        // Sign-off
        content.append("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%">
                  <tr>
                    <td style="padding-top:10px;border-top:1px solid #E2E8F0;">
                      <p style="margin:12px 0 2px 0;font-size:14px;font-weight:600;color:#059669;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        Welcome aboard!
                      </p>
                      <p style="margin:0;font-size:15px;font-weight:700;color:#172554;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                        FleetOps Security &amp; Support Team
                      </p>
                    </td>
                  </tr>
                </table>
                """);

        String htmlBody = wrapWithFleetOpsLayout(
                "Enterprise Logistics Management",
                preheader,
                content.toString(),
                "FleetOps – Enterprise Logistics Management",
                currentYear
        );

        String textBody = "FleetOps – Enterprise Logistics Management\n"
                + "=============================================\n\n"
                + "Welcome to FleetOps!\n"
                + "Your account has been successfully created.\n\n"
                + "Hello, " + rawName + "!\n\n"
                + "Thank you for joining FleetOps. Your account has been successfully registered, and you can now access the FleetOps platform using your registered credentials.\n\n"
                + roleSummary + "\n\n"
                + "Account Summary:\n"
                + "- Full Name: " + rawName + "\n"
                + "- Registered Email: " + rawEmail + "\n"
                + "- Assigned Role: " + roleDisplay + "\n"
                + "- Registration Date: " + registrationDate + "\n"
                + "- Account Status: " + accountStatus + "\n\n"
                + (hasLoginUrl ? "Access Your FleetOps Account:\n" + rawLoginUrl + "\n\n" : "")
                + "Additional Information:\n"
                + "Your FleetOps account provides access to the features assigned to your role. Depending on your assigned permissions, you can manage logistics operations, coordinate shipments, monitor deliveries, or access your driver portal.\n\n"
                + "Security Information:\n"
                + "Your account credentials are private. Never share your password with anyone. FleetOps will never request your password through email.\n\n"
                + "Welcome aboard!\n"
                + "FleetOps Security & Support Team\n\n"
                + "FleetOps – Enterprise Logistics Management\n"
                + "© " + currentYear + " FleetOps. All rights reserved.";

        return new RenderedEmail(WELCOME_SUBJECT, htmlBody, textBody);
    }

    public String buildRoleSpecificSummary(Role role) {
        if (role == null) {
            return "Your FleetOps account has been successfully created.";
        }
        return switch (role) {
            case ADMIN -> "Your FleetOps administrator account has been successfully created.";
            case DISPATCHER -> "Your FleetOps dispatcher account has been successfully created. You can now coordinate shipments and delivery operations according to your permissions.";
            case DRIVER -> "Your FleetOps driver account has been successfully created. You can now access your assigned deliveries and driver portal.";
        };
    }

    private String formatRoleDisplay(Role role) {
        if (role == null) return "Driver";
        return switch (role) {
            case ADMIN -> "Administrator (ADMIN)";
            case DISPATCHER -> "Dispatcher (DISPATCHER)";
            case DRIVER -> "Driver (DRIVER)";
        };
    }

    private String wrapWithFleetOpsLayout(
            String headerTagline,
            String preheader,
            String innerContentHtml,
            String footerBrandLine,
            int year
    ) {
        return String.format("""
                <!DOCTYPE html>
                <html lang="en" xmlns="http://www.w3.org/1999/xhtml" xmlns:v="urn:schemas-microsoft-com:vml" xmlns:o="urn:schemas-microsoft-com:office:office">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <meta http-equiv="X-UA-Compatible" content="IE=edge" />
                  <meta name="x-apple-disable-message-reformatting" />
                  <title>FleetOps</title>
                  <!--[if mso]>
                  <noscript>
                    <xml>
                      <o:OfficeDocumentSettings>
                        <o:PixelsPerInch>96</o:PixelsPerInch>
                      </o:OfficeDocumentSettings>
                    </xml>
                  </noscript>
                  <![endif]-->
                  <style type="text/css">
                    body, table, td, a { -webkit-text-size-adjust: 100%%; -ms-text-size-adjust: 100%%; }
                    table, td { mso-table-lspace: 0pt; mso-table-rspace: 0pt; }
                    img { border: 0; line-height: 100%%; outline: none; text-decoration: none; }
                    table { border-collapse: collapse !important; }
                    body { margin: 0 !important; padding: 0 !important; width: 100%% !important; background-color: #F3F6FC; }
                    @media only screen and (max-width: 620px) {
                      .email-container { width: 100%% !important; border-radius: 12px !important; }
                      .mobile-pad { padding: 24px 20px !important; }
                      .header-pad { padding: 26px 20px !important; }
                      .otp-digits { font-size: 28px !important; letter-spacing: 6px !important; padding-left: 6px !important; }
                    }
                  </style>
                </head>
                <body style="margin:0;padding:0;background-color:#F3F6FC;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;color:#172554;">
                  <!-- Hidden Preheader -->
                  <div style="display:none;font-size:1px;line-height:1px;max-height:0px;max-width:0px;opacity:0;overflow:hidden;mso-hide:all;">
                    %s
                  </div>
                  <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="background-color:#F3F6FC;">
                    <tr>
                      <td align="center" style="padding:32px 16px;">
                        <!--[if mso]>
                        <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="600" align="center">
                        <tr><td>
                        <![endif]-->
                        <table role="presentation" class="email-container" cellspacing="0" cellpadding="0" border="0" width="100%%" style="max-width:600px;background-color:#FFFFFF;border-radius:18px;border:1px solid #E2E8F0;overflow:hidden;box-shadow:0 12px 32px rgba(20,43,92,0.08);">
                          <!-- Brand Header -->
                          <tr>
                            <td class="header-pad" style="background-color:#142B5C;background-image:linear-gradient(135deg,#142B5C 0%%,#1E40AF 52%%,#2563EB 100%%);padding:30px 36px;">
                              <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%">
                                <tr>
                                  <td valign="middle">
                                    <table role="presentation" cellspacing="0" cellpadding="0" border="0">
                                      <tr>
                                        <td align="center" valign="middle" style="width:42px;height:42px;background-color:#2563EB;border:1px solid rgba(255,255,255,0.35);border-radius:11px;color:#FFFFFF;font-size:16px;font-weight:800;letter-spacing:-0.02em;font-family:'Segoe UI',Arial,sans-serif;">
                                          FO
                                        </td>
                                        <td valign="middle" style="padding-left:13px;">
                                          <div style="font-size:21px;font-weight:800;color:#FFFFFF;letter-spacing:-0.02em;line-height:1.15;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                                            FleetOps
                                          </div>
                                          <div style="font-size:11px;font-weight:600;letter-spacing:0.12em;text-transform:uppercase;color:#BFDBFE;margin-top:3px;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                                            %s
                                          </div>
                                        </td>
                                      </tr>
                                    </table>
                                  </td>
                                  <td align="right" valign="middle" style="display:none;mso-hide:all;">
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                          <!-- Main Body -->
                          <tr>
                            <td class="mobile-pad" style="padding:36px 36px 30px 36px;background-color:#FFFFFF;">
                              %s
                            </td>
                          </tr>
                          <!-- Footer -->
                          <tr>
                            <td style="background-color:#F8FAFC;border-top:1px solid #E2E8F0;padding:22px 36px;text-align:center;">
                              <div style="font-size:13px;font-weight:700;color:#142B5C;margin-bottom:4px;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                                %s
                              </div>
                              <div style="font-size:12px;color:#64748B;line-height:1.5;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                                Delivery Route &amp; Vehicle Capacity Management Platform
                              </div>
                              <div style="font-size:11px;color:#94A3B8;margin-top:8px;font-family:'Segoe UI',-apple-system,BlinkMacSystemFont,Roboto,'Helvetica Neue',Arial,sans-serif;">
                                &copy; %d FleetOps. All rights reserved.
                              </div>
                            </td>
                          </tr>
                        </table>
                        <!--[if mso]>
                        </td></tr></table>
                        <![endif]-->
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """,
                escapeHtml(preheader),
                escapeHtml(headerTagline),
                innerContentHtml,
                escapeHtml(footerBrandLine),
                year
        );
    }

    private String escapeHtml(String input) {
        if (input == null) return "";
        StringBuilder sb = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            switch (c) {
                case '&' -> sb.append("&amp;");
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
