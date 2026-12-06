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
    public static final String REGISTRATION_PENDING_SUBJECT = "FleetOps – Registration Successful | Awaiting Admin Approval";
    public static final String ACCOUNT_APPROVED_SUBJECT = "FleetOps – Your Account Has Been Approved! You Can Now Log In";
    public static final String ACCOUNT_REJECTED_SUBJECT = "FleetOps – Registration Review Update";
    public static final String ADMIN_APPROVAL_REQUIRED_SUBJECT = "New User Registration – Approval Required";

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

    /**
     * EMAIL 1 – Registration Successful, Awaiting Admin Approval.
     */
    public RenderedEmail buildRegistrationPendingEmail(UserDTO user) {
        String rawName = user != null && user.getName() != null && !user.getName().isBlank()
                ? user.getName().trim() : "User";
        String rawEmail = user != null && user.getEmail() != null ? user.getEmail().trim() : "";
        Role role = user != null && user.getRole() != null ? user.getRole() : Role.DRIVER;
        String roleLabel = role == Role.DISPATCHER ? "Dispatcher" : "Driver";
        LocalDateTime created = user != null && user.getCreatedAt() != null ? user.getCreatedAt() : LocalDateTime.now();
        String regDate = DATE_FORMATTER.format(created);
        int currentYear = Year.now().getValue();

        String safeName = escapeHtml(rawName);
        String safeEmail = escapeHtml(rawEmail);
        String safeRole = escapeHtml(roleLabel);
        String safeDate = escapeHtml(regDate);
        String preheader = "Registration successful for " + rawName + ". Your account is awaiting Admin approval.";

        String content = String.format("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:20px;">
                  <tr>
                    <td align="left">
                      <span style="display:inline-block;background-color:#FFFBEB;border:1px solid #FDE68A;border-radius:999px;padding:6px 14px;font-size:11px;font-weight:700;letter-spacing:0.06em;text-transform:uppercase;color:#B45309;">
                        &#9203; Pending Admin Approval
                      </span>
                    </td>
                  </tr>
                </table>
                <h1 style="margin:0 0 10px 0;font-size:24px;line-height:1.3;font-weight:800;color:#172554;">
                  Welcome to FleetOps!
                </h1>
                <p style="margin:0 0 18px 0;font-size:15px;line-height:1.6;color:#334155;">
                  Dear %s,<br/><br/>
                  Your registration has been successfully completed.
                </p>
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:20px;background-color:#F8FAFC;border:1px solid #E2E8F0;border-radius:12px;">
                  <tr>
                    <td style="padding:18px 20px;font-size:13.5px;line-height:1.75;color:#1E293B;">
                      <div style="font-size:11px;font-weight:700;text-transform:uppercase;letter-spacing:0.08em;color:#64748B;margin-bottom:8px;">
                        Account Registration Summary
                      </div>
                      <div><strong>Name:</strong> %s</div>
                      <div><strong>Registered Email:</strong> %s</div>
                      <div><strong>Account Role:</strong> %s</div>
                      <div><strong>Registration Date:</strong> %s</div>
                      <div><strong>Registration Status:</strong> <span style="color:#B45309;font-weight:700;">Pending Admin Approval</span></div>
                    </td>
                  </tr>
                </table>
                <p style="margin:0 0 12px 0;font-size:14px;line-height:1.65;color:#475569;">
                  Your account is currently awaiting verification and approval from the FleetOps Administrator.
                  You will receive another email notification once the Administrator reviews and approves your registration.
                </p>
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:22px;">
                  <tr>
                    <td style="background-color:#FFFBEB;border:1px solid #FDE68A;border-left:4px solid #F59E0B;border-radius:10px;padding:13px 16px;font-size:13px;line-height:1.55;color:#92400E;">
                      <strong>Portal Login Notice:</strong> Please note that you cannot log in to the FleetOps portal until your account is approved.
                    </td>
                  </tr>
                </table>
                <p style="margin:0;font-size:14px;line-height:1.65;color:#334155;">
                  Thank you for registering with FleetOps.<br/><br/>
                  Regards,<br/>
                  <strong>FleetOps Administration Team</strong><br/>
                  <span style="color:#64748B;font-size:12.5px;">Enterprise Logistics Management System</span>
                </p>
                """, safeName, safeName, safeEmail, safeRole, safeDate);

        String htmlBody = wrapWithFleetOpsLayout(
                "Enterprise Logistics Management",
                preheader,
                content,
                "FleetOps – Enterprise Logistics Management",
                currentYear
        );

        String textBody = "Dear " + rawName + ",\n\n"
                + "Welcome to FleetOps!\n"
                + "Your registration has been successfully completed.\n\n"
                + "Your account has been created with the following details:\n"
                + "Name: " + rawName + "\n"
                + "Registered Email: " + rawEmail + "\n"
                + "Account Role: " + roleLabel + "\n"
                + "Registration Status: Pending Admin Approval\n\n"
                + "Your account is currently awaiting verification and approval from the FleetOps Administrator.\n"
                + "You will receive another email notification once the Administrator reviews and approves your registration.\n"
                + "Please note that you cannot log in to the FleetOps portal until your account is approved.\n\n"
                + "Thank you for registering with FleetOps.\n\n"
                + "Regards,\n"
                + "FleetOps Administration Team\n"
                + "Enterprise Logistics Management System";

        return new RenderedEmail(REGISTRATION_PENDING_SUBJECT, htmlBody, textBody);
    }

    /**
     * EMAIL 2 – Admin Approved Account (User can now log in).
     */
    public RenderedEmail buildAccountApprovedEmail(UserDTO user, String loginUrl) {
        String rawName = user != null && user.getName() != null && !user.getName().isBlank()
                ? user.getName().trim() : "User";
        String rawEmail = user != null && user.getEmail() != null ? user.getEmail().trim() : "";
        Role role = user != null && user.getRole() != null ? user.getRole() : Role.DRIVER;
        String roleLabel = role == Role.DISPATCHER ? "Dispatcher" : "Driver";
        String nextStepCopy = role == Role.DRIVER
                ? "After logging in, please complete your Driver Profile and submit the required professional credentials if they are still pending."
                : "You can now access the Dispatcher Portal and begin your authorized operational activities.";
        String rawLoginUrl = loginUrl != null ? loginUrl.trim() : "";
        boolean hasLoginUrl = !rawLoginUrl.isBlank();
        int currentYear = Year.now().getValue();

        String safeName = escapeHtml(rawName);
        String safeEmail = escapeHtml(rawEmail);
        String safeRole = escapeHtml(roleLabel);
        String safeNextStep = escapeHtml(nextStepCopy);
        String safeLoginUrl = escapeHtml(rawLoginUrl);
        String preheader = "Congratulations " + rawName + "! Your FleetOps account has been approved.";

        String buttonBlock = hasLoginUrl ? String.format("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin:22px 0;">
                  <tr>
                    <td align="center">
                      <a href="%s" target="_blank" style="display:inline-block;background-color:#059669;border-radius:10px;color:#FFFFFF;font-size:14px;font-weight:700;padding:13px 28px;text-decoration:none;">
                        Log In to FleetOps Portal &rarr;
                      </a>
                      <div style="margin-top:8px;font-size:12px;color:#64748B;">
                        Portal link: <a href="%s" style="color:#2563EB;word-break:break-all;">%s</a>
                      </div>
                    </td>
                  </tr>
                </table>
                """, safeLoginUrl, safeLoginUrl, safeLoginUrl) : "";

        String content = String.format("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:20px;">
                  <tr>
                    <td align="left">
                      <span style="display:inline-block;background-color:#ECFDF5;border:1px solid #A7F3D0;border-radius:999px;padding:6px 14px;font-size:11px;font-weight:700;letter-spacing:0.06em;text-transform:uppercase;color:#059669;">
                        &#10003; Account Approved
                      </span>
                    </td>
                  </tr>
                </table>
                <h1 style="margin:0 0 10px 0;font-size:24px;line-height:1.3;font-weight:800;color:#172554;">
                  Congratulations! Your Account Is Active
                </h1>
                <p style="margin:0 0 18px 0;font-size:15px;line-height:1.65;color:#334155;">
                  Dear %s,<br/><br/>
                  Congratulations! Your FleetOps registration has been reviewed and approved by the Administrator.
                  Your account is now active, and you can log in to the FleetOps portal.
                </p>
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:18px;background-color:#F8FAFC;border:1px solid #E2E8F0;border-radius:12px;">
                  <tr>
                    <td style="padding:18px 20px;font-size:13.5px;line-height:1.75;color:#1E293B;">
                      <div style="font-size:11px;font-weight:700;text-transform:uppercase;letter-spacing:0.08em;color:#64748B;margin-bottom:8px;">
                        Account Details
                      </div>
                      <div><strong>Name:</strong> %s</div>
                      <div><strong>Email:</strong> %s</div>
                      <div><strong>Role:</strong> %s</div>
                      <div><strong>Account Status:</strong> <span style="color:#059669;font-weight:700;">Approved</span></div>
                    </td>
                  </tr>
                </table>
                <p style="margin:0 0 12px 0;font-size:14px;line-height:1.65;color:#475569;">
                  You can now access FleetOps using your registered email address and password.
                </p>
                <p style="margin:0 0 18px 0;font-size:13.5px;line-height:1.6;color:#172554;background-color:#EFF6FF;border-left:4px solid #2563EB;border-radius:8px;padding:12px 16px;">
                  %s
                </p>
                %s
                <p style="margin:0;font-size:14px;line-height:1.65;color:#334155;">
                  Thank you for joining FleetOps.<br/><br/>
                  Regards,<br/>
                  <strong>FleetOps Administration Team</strong><br/>
                  <span style="color:#64748B;font-size:12.5px;">Enterprise Logistics Management System</span>
                </p>
                """, safeName, safeName, safeEmail, safeRole, safeNextStep, buttonBlock);

        String htmlBody = wrapWithFleetOpsLayout(
                "Enterprise Logistics Management",
                preheader,
                content,
                "FleetOps – Enterprise Logistics Management",
                currentYear
        );

        String textBody = "Dear " + rawName + ",\n\n"
                + "Congratulations!\n"
                + "Your FleetOps registration has been reviewed and approved by the Administrator.\n"
                + "Your account is now active, and you can log in to the FleetOps portal.\n\n"
                + "Account Details:\n"
                + "Name: " + rawName + "\n"
                + "Email: " + rawEmail + "\n"
                + "Role: " + roleLabel + "\n"
                + "Account Status: Approved\n\n"
                + "You can now access FleetOps using your registered email address and password.\n"
                + nextStepCopy + "\n\n"
                + (hasLoginUrl ? "Login URL: " + rawLoginUrl + "\n\n" : "")
                + "Thank you for joining FleetOps.\n\n"
                + "Regards,\n"
                + "FleetOps Administration Team\n"
                + "Enterprise Logistics Management System";

        return new RenderedEmail(ACCOUNT_APPROVED_SUBJECT, htmlBody, textBody);
    }

    /**
     * Registration Rejected Notification Email.
     */
    public RenderedEmail buildAccountRejectedEmail(UserDTO user, String reason) {
        String rawName = user != null && user.getName() != null && !user.getName().isBlank()
                ? user.getName().trim() : "User";
        String rawEmail = user != null && user.getEmail() != null ? user.getEmail().trim() : "";
        Role role = user != null && user.getRole() != null ? user.getRole() : Role.DRIVER;
        String roleLabel = role == Role.DISPATCHER ? "Dispatcher" : "Driver";
        String rawReason = reason != null && !reason.isBlank()
                ? reason.trim() : "Your registration details could not be verified at this time.";
        int currentYear = Year.now().getValue();

        String content = String.format("""
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:20px;">
                  <tr>
                    <td align="left">
                      <span style="display:inline-block;background-color:#FFF1F2;border:1px solid #FECDD3;border-radius:999px;padding:6px 14px;font-size:11px;font-weight:700;letter-spacing:0.06em;text-transform:uppercase;color:#BE123C;">
                        Registration Not Approved
                      </span>
                    </td>
                  </tr>
                </table>
                <h1 style="margin:0 0 10px 0;font-size:22px;line-height:1.3;font-weight:800;color:#172554;">
                  FleetOps Registration Review Update
                </h1>
                <p style="margin:0 0 16px 0;font-size:14.5px;line-height:1.65;color:#334155;">
                  Dear %s,<br/><br/>
                  Thank you for applying for a %s account on FleetOps (%s). After reviewing your registration, the Administrator has not approved this request at this time.
                </p>
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:18px;">
                  <tr>
                    <td style="background-color:#FFF1F2;border:1px solid #FECDD3;border-left:4px solid #E11D48;border-radius:10px;padding:14px 16px;font-size:13.5px;line-height:1.6;color:#881337;">
                      <strong>Review Reason:</strong> %s
                    </td>
                  </tr>
                </table>
                <p style="margin:0 0 20px 0;font-size:14px;line-height:1.65;color:#475569;">
                  If you believe this was an error or wish to clarify your details for review, please contact the FleetOps Administrator directly. Portal login remains disabled for unapproved accounts.
                </p>
                <p style="margin:0;font-size:14px;line-height:1.65;color:#334155;">
                  Regards,<br/>
                  <strong>FleetOps Administration Team</strong><br/>
                  <span style="color:#64748B;font-size:12.5px;">Enterprise Logistics Management System</span>
                </p>
                """, escapeHtml(rawName), escapeHtml(roleLabel), escapeHtml(rawEmail), escapeHtml(rawReason));

        String htmlBody = wrapWithFleetOpsLayout(
                "Enterprise Logistics Management",
                "Update regarding your FleetOps registration review.",
                content,
                "FleetOps – Enterprise Logistics Management",
                currentYear
        );

        String textBody = "Dear " + rawName + ",\n\n"
                + "After reviewing your FleetOps registration (" + roleLabel + " - " + rawEmail + "), your account was not approved.\n"
                + "Reason: " + rawReason + "\n\n"
                + "Next Steps: Please contact the FleetOps Administrator if you wish to clarify your application details.\n\n"
                + "Regards,\nFleetOps Administration Team\nEnterprise Logistics Management System";

        return new RenderedEmail(ACCOUNT_REJECTED_SUBJECT, htmlBody, textBody);
    }

    /**
     * Admin Alert Email for new pending registration.
     */
    public RenderedEmail buildAdminNewUserAlertEmail(UserDTO newUser, String approvalsUrl) {
        String rawName = newUser != null && newUser.getName() != null ? newUser.getName().trim() : "User";
        String rawEmail = newUser != null && newUser.getEmail() != null ? newUser.getEmail().trim() : "";
        Role role = newUser != null && newUser.getRole() != null ? newUser.getRole() : Role.DRIVER;
        String roleSentence = role == Role.DISPATCHER
                ? "A new Dispatcher has registered and is waiting for approval."
                : "A new Driver has registered and is waiting for approval.";
        LocalDateTime created = newUser != null && newUser.getCreatedAt() != null ? newUser.getCreatedAt() : LocalDateTime.now();
        String dateFormatted = DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH).format(created);
        boolean hasUrl = approvalsUrl != null && !approvalsUrl.isBlank();
        int currentYear = Year.now().getValue();

        String cta = hasUrl ? String.format("""
                <p style="margin:20px 0;">
                  <a href="%s" target="_blank" style="display:inline-block;background-color:#2563EB;border-radius:10px;color:#FFFFFF;font-size:13.5px;font-weight:700;padding:12px 24px;text-decoration:none;">
                    Review Pending Approvals &rarr;
                  </a>
                </p>
                """, escapeHtml(approvalsUrl)) : "";

        String content = String.format("""
                <span style="display:inline-block;background-color:#EFF6FF;border:1px solid #BFDBFE;border-radius:999px;padding:6px 14px;font-size:11px;font-weight:700;color:#1D4ED8;margin-bottom:14px;">
                  Admin Action Required
                </span>
                <h1 style="margin:0 0 12px 0;font-size:21px;font-weight:800;color:#172554;">
                  New User Registration – Approval Required
                </h1>
                <p style="margin:0 0 16px 0;font-size:14.5px;line-height:1.6;color:#334155;">
                  %s
                </p>
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="background-color:#F8FAFC;border:1px solid #E2E8F0;border-radius:12px;">
                  <tr>
                    <td style="padding:16px 18px;font-size:13.5px;line-height:1.75;color:#1E293B;">
                      <div><strong>Name:</strong> %s</div>
                      <div><strong>Email:</strong> %s</div>
                      <div><strong>Role:</strong> %s</div>
                      <div><strong>Registration Date:</strong> %s</div>
                      <div><strong>Status:</strong> <span style="color:#B45309;font-weight:700;">Pending Approval</span></div>
                    </td>
                  </tr>
                </table>
                %s
                """, escapeHtml(roleSentence), escapeHtml(rawName), escapeHtml(rawEmail), role.name(), escapeHtml(dateFormatted), cta);

        String htmlBody = wrapWithFleetOpsLayout(
                "Enterprise Administration Alert",
                roleSentence + " (" + rawName + ")",
                content,
                "FleetOps – Enterprise Logistics Management",
                currentYear
        );

        String textBody = "New User Registration – Approval Required\n\n"
                + roleSentence + "\n"
                + "Name: " + rawName + "\n"
                + "Email: " + rawEmail + "\n"
                + "Role: " + role.name() + "\n"
                + "Registration Date: " + dateFormatted + "\n"
                + "Status: Pending Approval\n"
                + (hasUrl ? "\nReview Approvals: " + approvalsUrl + "\n" : "");

        return new RenderedEmail(ADMIN_APPROVAL_REQUIRED_SUBJECT, htmlBody, textBody);
    }

    public RenderedEmail buildTwoFactorOtpEmail(String otp, int expiryMinutes, String purposeLabel) {
        String safeOtp = escapeHtml(otp != null ? otp.trim() : "");
        String safePurpose = escapeHtml(purposeLabel != null && !purposeLabel.isBlank()
                ? purposeLabel : "Two-Factor Authentication Verification");
        int validMinutes = expiryMinutes > 0 ? expiryMinutes : 5;
        int currentYear = Year.now().getValue();

        String content = String.format("""
                <h1 style="margin:0 0 10px 0;font-size:22px;font-weight:700;color:#172554;">%s</h1>
                <p style="margin:0 0 20px 0;font-size:15px;line-height:1.65;color:#64748B;">
                  Enter the one-time security code below to complete verification for your FleetOps account. This code expires in %d minutes.
                </p>
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:20px;">
                  <tr>
                    <td align="center" style="background-color:#EFF6FF;border:1px solid #BFDBFE;border-radius:14px;padding:24px;">
                      <span class="otp-digits" style="font-family:'SFMono-Regular',Consolas,monospace;font-size:34px;font-weight:800;letter-spacing:10px;color:#142B5C;">%s</span>
                    </td>
                  </tr>
                </table>
                <p style="margin:0;font-size:12px;color:#64748B;">If you did not initiate this security verification, please change your password immediately.</p>
                """, safePurpose, validMinutes, safeOtp);

        String htmlBody = wrapWithFleetOpsLayout(
                "Two-Factor Security Verification",
                "Your FleetOps 2FA code expires in " + validMinutes + " minutes",
                content,
                "FleetOps Security Team",
                currentYear
        );
        String textBody = safePurpose + "\n\nVerification Code: " + safeOtp
                + "\nExpires in: " + validMinutes + " minutes.\nDo not share this code with anyone.";
        return new RenderedEmail("FleetOps Security – Two-Factor Verification Code", htmlBody, textBody);
    }

    public RenderedEmail buildSecurityAlertEmail(String userName, String eventTitle, String eventSummary) {
        String safeName = escapeHtml(userName != null && !userName.isBlank() ? userName : "User");
        String safeTitle = escapeHtml(eventTitle != null ? eventTitle : "Account Security Update");
        String safeSummary = escapeHtml(eventSummary != null ? eventSummary : "A security change occurred on your FleetOps account.");
        String timestamp = DATE_FORMATTER.format(LocalDateTime.now());
        int currentYear = Year.now().getValue();

        String content = String.format("""
                <h1 style="margin:0 0 10px 0;font-size:22px;font-weight:700;color:#172554;">%s</h1>
                <p style="margin:0 0 16px 0;font-size:15px;line-height:1.65;color:#64748B;">
                  Hello %s, we are notifying you of the following security event on your FleetOps account:
                </p>
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:20px;">
                  <tr>
                    <td style="background-color:#F8FAFC;border:1px solid #E2E8F0;border-left:4px solid #2563EB;border-radius:10px;padding:16px;font-size:14px;color:#1E293B;">
                      <div style="font-weight:700;margin-bottom:6px;">%s</div>
                      <div style="color:#475569;margin-bottom:8px;">%s</div>
                      <div style="font-size:12px;color:#64748B;">Timestamp: %s</div>
                    </td>
                  </tr>
                </table>
                <p style="margin:0;font-size:12px;color:#64748B;">If you did not authorize this action, please reset your password and contact your administrator immediately.</p>
                """, safeTitle, safeName, safeTitle, safeSummary, escapeHtml(timestamp));

        String htmlBody = wrapWithFleetOpsLayout(
                "Account Security Alert",
                eventTitle,
                content,
                "FleetOps Security Team",
                currentYear
        );
        String textBody = eventTitle + "\n\n" + eventSummary + "\nTimestamp: " + timestamp;
        return new RenderedEmail("FleetOps Security Alert – " + eventTitle, htmlBody, textBody);
    }

    public RenderedEmail buildAdminInvitationEmail(
            String invitedName,
            String invitedEmail,
            Role role,
            String inviterName,
            String inviterEmail,
            String acceptUrl,
            LocalDateTime expiresAt
    ) {
        String safeName = escapeHtml(invitedName != null && !invitedName.isBlank() ? invitedName : "Administrator");
        String safeEmail = escapeHtml(invitedEmail != null ? invitedEmail : "");
        String safeInviterName = escapeHtml(inviterName != null && !inviterName.isBlank() ? inviterName : "FleetOps Super Admin");
        String safeInviterEmail = escapeHtml(inviterEmail != null ? inviterEmail : "");
        String roleDisplay = formatRoleDisplay(role != null ? role : Role.ADMIN);
        String expiryDisplay = expiresAt != null ? DATE_FORMATTER.format(expiresAt) : "48 hours from receipt";
        String safeUrl = escapeHtml(acceptUrl != null ? acceptUrl : "");
        int currentYear = Year.now().getValue();

        String content = String.format("""
                <div style="display:inline-block;padding:6px 12px;border-radius:9999px;background-color:#EFF6FF;border:1px solid #BFDBFE;color:#1D4ED8;font-size:11px;font-weight:700;letter-spacing:0.06em;text-transform:uppercase;margin-bottom:16px;">
                  Administrator Invitation
                </div>
                <h1 style="margin:0 0 12px 0;font-size:22px;font-weight:700;color:#172554;">You are invited to join FleetOps</h1>
                <p style="margin:0 0 18px 0;font-size:15px;line-height:1.65;color:#475569;">
                  Hello <strong>%s</strong>, <strong>%s</strong> (%s) has invited you to activate an administrator account on <strong>FleetOps</strong>.
                </p>
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" width="100%%" style="margin-bottom:22px;background-color:#F8FAFC;border:1px solid #E2E8F0;border-radius:12px;">
                  <tr>
                    <td style="padding:16px 20px;font-size:13px;line-height:1.7;color:#1E293B;">
                      <div><strong>Assigned Role:</strong> %s</div>
                      <div><strong>Account Email:</strong> %s</div>
                      <div><strong>Invitation Expires:</strong> %s</div>
                    </td>
                  </tr>
                </table>
                <table role="presentation" cellspacing="0" cellpadding="0" border="0" style="margin:0 0 22px 0;">
                  <tr>
                    <td align="center" style="border-radius:10px;background-color:#1D4ED8;">
                      <a href="%s" target="_blank" style="display:inline-block;padding:13px 24px;font-size:14px;font-weight:700;color:#FFFFFF;text-decoration:none;border-radius:10px;">
                        Accept or Review Invitation
                      </a>
                    </td>
                  </tr>
                </table>
                <p style="margin:0 0 12px 0;font-size:12px;line-height:1.6;color:#64748B;">
                  If the button does not work, copy and paste this link into your browser:<br />
                  <a href="%s" style="color:#1D4ED8;word-break:break-all;">%s</a>
                </p>
                <p style="margin:0;font-size:12px;line-height:1.6;color:#64748B;">
                  This single-use link is bound to <strong>%s</strong>. You can accept and set your password or decline the invitation on the linked page. If you were not expecting this invitation, simply decline it or ignore this email.
                </p>
                """,
                safeName, safeInviterName, safeInviterEmail,
                escapeHtml(roleDisplay), safeEmail, escapeHtml(expiryDisplay),
                safeUrl, safeUrl, safeUrl, safeEmail
        );

        String htmlBody = wrapWithFleetOpsLayout(
                "Enterprise Administrator Access",
                "You have been invited as a " + roleDisplay + " on FleetOps.",
                content,
                "FleetOps Identity & Access Management",
                currentYear
        );

        String textBody = """
                FleetOps Administrator Invitation

                Hello %s,

                %s (%s) has invited you to join FleetOps as %s.
                Account Email: %s
                Expires: %s

                Accept or decline this invitation using the single-use link below:
                %s

                If you were not expecting this invitation, you may decline it from the link or disregard this email.
                """.formatted(
                invitedName != null ? invitedName : "Administrator",
                inviterName != null ? inviterName : "FleetOps Super Admin",
                inviterEmail != null ? inviterEmail : "",
                roleDisplay,
                invitedEmail != null ? invitedEmail : "",
                expiryDisplay,
                acceptUrl != null ? acceptUrl : ""
        );

        return new RenderedEmail("FleetOps – You're Invited as " + roleDisplay, htmlBody, textBody);
    }

    public String buildRoleSpecificSummary(Role role) {
        if (role == null) {
            return "Your FleetOps account has been successfully created.";
        }
        return switch (role) {
            case SUPER_ADMIN -> "Your FleetOps Super Administrator account has been successfully created with full platform governance permissions.";
            case ADMIN -> "Your FleetOps administrator account has been successfully created.";
            case DISPATCHER -> "Your FleetOps dispatcher account has been successfully created. You can now coordinate shipments and delivery operations according to your permissions.";
            case DRIVER -> "Your FleetOps driver account has been successfully created. You can now access your assigned deliveries and driver portal.";
        };
    }

    private String formatRoleDisplay(Role role) {
        if (role == null) return "Driver";
        return switch (role) {
            case SUPER_ADMIN -> "Super Administrator (SUPER_ADMIN)";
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
