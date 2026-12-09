package com.fleetops.service;

import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.http.HttpRequestInitializer;
import com.google.api.client.http.HttpResponseException;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.gmail.Gmail;
import com.google.api.services.gmail.model.Message;
import com.google.auth.http.HttpCredentialsAdapter;
import com.google.auth.oauth2.UserCredentials;
import jakarta.mail.Session;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.Properties;

/**
 * Sends FleetOps transactional MIME emails exclusively via the official Google Gmail API over HTTPS
 * (POST https://gmail.googleapis.com/gmail/v1/users/me/messages/send).
 * Never uses JavaMail SMTPTransport or connects to SMTP ports 25/465/587.
 */
@Slf4j
@Service
public class GmailApiEmailService {

    private static final String APPLICATION_NAME = "FleetOps Logistics Platform";
    private static final String GMAIL_USER_ME = "me";
    private static final int HTTP_CONNECT_TIMEOUT_MS = 10_000;
    private static final int HTTP_READ_TIMEOUT_MS = 15_000;
    private static final int MAX_TRANSIENT_ATTEMPTS = 3;

    @FunctionalInterface
    interface GmailMessageSender {
        Message send(UserCredentials credentials, Message rawMessage) throws IOException;
    }

    private final GmailOAuthService gmailOAuthService;
    private GmailMessageSender messageSender;
    private volatile NetHttpTransport httpTransport;

    @Autowired
    public GmailApiEmailService(GmailOAuthService gmailOAuthService) {
        this.gmailOAuthService = gmailOAuthService;
        this.messageSender = this::executeGmailApiSend;
    }

    void setMessageSenderForTesting(GmailMessageSender messageSender) {
        if (messageSender != null) {
            this.messageSender = messageSender;
        }
    }

    public boolean isConfigured() {
        return gmailOAuthService != null && gmailOAuthService.isReady();
    }

    public String describeConfigurationIssue() {
        if (gmailOAuthService == null) {
            return "gmailOAuthService bean unavailable";
        }
        return gmailOAuthService.describeConfigurationIssue();
    }

    /**
     * Builds an RFC 2822 multipart MIME email (plain-text + HTML UTF-8), encodes it in
     * Base64 URL-safe format, and sends it through Gmail API users.messages.send over HTTPS.
     *
     * @return Gmail API message ID when delivery is accepted by Google.
     */
    public String sendEmail(
            String toEmail,
            String senderDisplayName,
            EmailTemplateService.RenderedEmail rendered
    ) throws Exception {
        if (!isConfigured()) {
            throw new IllegalStateException("Gmail API OAuth2 delivery is not configured or disabled.");
        }
        String cleanRecipient = validateRecipient(toEmail);
        String senderEmail = gmailOAuthService.getSenderEmail();
        validateSender(senderEmail);

        MimeMessage mimeMessage = buildMimeMessage(senderEmail, senderDisplayName, cleanRecipient, rendered);
        Message gmailMessage = encodeToGmailMessage(mimeMessage);

        boolean refreshedAfter401 = false;
        UserCredentials credentials = gmailOAuthService.getCredentials();

        for (int attempt = 1; attempt <= MAX_TRANSIENT_ATTEMPTS; attempt++) {
            try {
                Message response = messageSender.send(credentials, gmailMessage);
                String messageId = response != null ? response.getId() : null;
                if (messageId == null || messageId.isBlank()) {
                    throw new IllegalStateException("Gmail API did not return a message ID.");
                }
                gmailOAuthService.recordSuccess(messageId);
                log.info("[FleetOps Gmail API] Email accepted over HTTPS (messageId={}, recipientDomain={}).",
                        messageId, extractDomain(cleanRecipient));
                return messageId;
            } catch (GoogleJsonResponseException gex) {
                int status = gex.getStatusCode();
                String reason = extractGoogleErrorReason(gex);

                if (status == 401 && !refreshedAfter401) {
                    refreshedAfter401 = true;
                    log.warn("[FleetOps Gmail API] Received HTTP 401; forcing OAuth2 access token refresh and retrying once.");
                    credentials = forceRefreshOrThrow();
                    continue;
                }
                if ((status == 429 || (status >= 500 && status < 600)) && attempt < MAX_TRANSIENT_ATTEMPTS) {
                    long backoffMs = attempt == 1 ? 400L : 1000L;
                    log.warn("[FleetOps Gmail API] Transient HTTP {} ({}) on attempt {}/{}; retrying in {}ms.",
                            status, reason, attempt, MAX_TRANSIENT_ATTEMPTS, backoffMs);
                    sleepBackoff(backoffMs);
                    continue;
                }
                String safeErr = "Gmail API rejected delivery with HTTP " + status + " (" + reason + ")";
                gmailOAuthService.recordFailure(safeErr);
                log.error("[FleetOps Gmail API] {} (recipientDomain={}).", safeErr, extractDomain(cleanRecipient));
                throw new IllegalStateException(safeErr, gex);
            } catch (HttpResponseException hex) {
                int status = hex.getStatusCode();
                if (status == 401 && !refreshedAfter401) {
                    refreshedAfter401 = true;
                    log.warn("[FleetOps Gmail OAuth] Received HTTP 401; forcing OAuth2 access token refresh and retrying once.");
                    credentials = forceRefreshOrThrow();
                    continue;
                }
                if ((status == 429 || (status >= 500 && status < 600)) && attempt < MAX_TRANSIENT_ATTEMPTS) {
                    long backoffMs = attempt == 1 ? 400L : 1000L;
                    log.warn("[FleetOps Gmail API] Transient HTTP {} on attempt {}/{}; retrying in {}ms.",
                            status, attempt, MAX_TRANSIENT_ATTEMPTS, backoffMs);
                    sleepBackoff(backoffMs);
                    continue;
                }
                String safeErr = "Gmail API HTTP " + status + " error";
                gmailOAuthService.recordFailure(safeErr);
                log.error("[FleetOps Gmail API] {} (recipientDomain={}).", safeErr, extractDomain(cleanRecipient));
                throw new IllegalStateException(safeErr, hex);
            } catch (IOException ioEx) {
                boolean transientNetwork = isTransientNetworkError(ioEx);
                if (transientNetwork && attempt < MAX_TRANSIENT_ATTEMPTS) {
                    long backoffMs = attempt == 1 ? 400L : 1000L;
                    log.warn("[FleetOps Gmail API] Network/timeout error ({}) on attempt {}/{}; retrying in {}ms.",
                            ioEx.getClass().getSimpleName(), attempt, MAX_TRANSIENT_ATTEMPTS, backoffMs);
                    sleepBackoff(backoffMs);
                    continue;
                }
                String safeErr = "Gmail API network/auth failure (" + ioEx.getClass().getSimpleName() + ": "
                        + sanitizeErrorMessage(ioEx.getMessage()) + ")";
                gmailOAuthService.recordFailure(safeErr);
                log.error("[FleetOps Gmail API] {} (recipientDomain={}).", safeErr, extractDomain(cleanRecipient));
                throw new IllegalStateException(safeErr, ioEx);
            }
        }
        throw new IllegalStateException("Gmail API delivery failed after retries.");
    }

    MimeMessage buildMimeMessage(
            String fromEmail,
            String senderDisplayName,
            String toEmail,
            EmailTemplateService.RenderedEmail rendered
    ) throws Exception {
        Session session = Session.getInstance(new Properties());
        MimeMessage message = new MimeMessage(session);

        String displayName = (senderDisplayName != null && !senderDisplayName.isBlank())
                ? senderDisplayName.trim()
                : "FleetOps";
        message.setFrom(new InternetAddress(fromEmail, displayName, StandardCharsets.UTF_8.name()));
        message.setRecipients(jakarta.mail.Message.RecipientType.TO, InternetAddress.parse(toEmail, true));
        message.setSubject(rendered != null && rendered.subject() != null ? rendered.subject() : "FleetOps Notification",
                StandardCharsets.UTF_8.name());

        MimeMultipart multipart = new MimeMultipart("alternative");

        MimeBodyPart textPart = new MimeBodyPart();
        String plain = rendered != null && rendered.textBody() != null ? rendered.textBody() : "";
        textPart.setText(plain, StandardCharsets.UTF_8.name(), "plain");
        multipart.addBodyPart(textPart);

        MimeBodyPart htmlPart = new MimeBodyPart();
        String html = rendered != null && rendered.htmlBody() != null ? rendered.htmlBody() : plain;
        htmlPart.setContent(html, "text/html; charset=UTF-8");
        multipart.addBodyPart(htmlPart);

        message.setContent(multipart);
        message.saveChanges();
        return message;
    }

    Message encodeToGmailMessage(MimeMessage mimeMessage) throws Exception {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        mimeMessage.writeTo(buffer);
        String encodedEmail = Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.toByteArray());
        Message message = new Message();
        message.setRaw(encodedEmail);
        return message;
    }

    private Message executeGmailApiSend(UserCredentials credentials, Message rawMessage) throws IOException {
        Gmail client = buildGmailClient(credentials);
        return client.users().messages().send(GMAIL_USER_ME, rawMessage).execute();
    }

    private Gmail buildGmailClient(UserCredentials credentials) throws IOException {
        try {
            NetHttpTransport transport = getOrCreateTransport();
            HttpCredentialsAdapter credentialsAdapter = new HttpCredentialsAdapter(credentials);
            HttpRequestInitializer requestInitializer = request -> {
                credentialsAdapter.initialize(request);
                request.setConnectTimeout(HTTP_CONNECT_TIMEOUT_MS);
                request.setReadTimeout(HTTP_READ_TIMEOUT_MS);
            };
            return new Gmail.Builder(transport, GsonFactory.getDefaultInstance(), requestInitializer)
                    .setApplicationName(APPLICATION_NAME)
                    .build();
        } catch (GeneralSecurityException gse) {
            throw new IOException("Unable to initialize Google HTTPS transport", gse);
        }
    }

    private NetHttpTransport getOrCreateTransport() throws GeneralSecurityException, IOException {
        if (httpTransport == null) {
            synchronized (this) {
                if (httpTransport == null) {
                    httpTransport = GoogleNetHttpTransport.newTrustedTransport();
                }
            }
        }
        return httpTransport;
    }

    private UserCredentials forceRefreshOrThrow() throws IOException {
        try {
            return gmailOAuthService.forceRefreshCredentials();
        } catch (IOException ex) {
            String safeErr = "OAuth2 refresh token rejected or expired (" + sanitizeErrorMessage(ex.getMessage()) + ")";
            gmailOAuthService.recordFailure(safeErr);
            throw ex;
        }
    }

    private String validateRecipient(String toEmail) {
        if (toEmail == null || toEmail.isBlank()) {
            log.warn("[FleetOps Gmail API] Recipient email validation failed: blank address.");
            throw new IllegalArgumentException("Recipient email address is required.");
        }
        String trimmed = toEmail.trim();
        try {
            InternetAddress[] parsed = InternetAddress.parse(trimmed, true);
            if (parsed.length != 1) {
                log.warn("[FleetOps Gmail API] Recipient email validation failed: multiple or empty addresses.");
                throw new IllegalArgumentException("Invalid recipient email address.");
            }
            parsed[0].validate();
            return parsed[0].getAddress();
        } catch (AddressException ex) {
            log.warn("[FleetOps Gmail API] Recipient email validation failed (domain={}, reason={}).",
                    extractDomain(trimmed), sanitizeErrorMessage(ex.getMessage()));
            throw new IllegalArgumentException("Invalid recipient email address.", ex);
        }
    }

    private void validateSender(String senderEmail) {
        if (senderEmail == null || senderEmail.isBlank()) {
            throw new IllegalStateException("GOOGLE_SENDER_EMAIL is required for Gmail API delivery.");
        }
        try {
            InternetAddress[] parsed = InternetAddress.parse(senderEmail.trim(), true);
            if (parsed.length != 1) {
                throw new IllegalStateException("GOOGLE_SENDER_EMAIL is invalid.");
            }
            parsed[0].validate();
        } catch (AddressException ex) {
            throw new IllegalStateException("GOOGLE_SENDER_EMAIL is invalid.", ex);
        }
    }

    private String extractGoogleErrorReason(GoogleJsonResponseException gex) {
        if (gex.getDetails() != null) {
            if (gex.getDetails().getErrors() != null && !gex.getDetails().getErrors().isEmpty()) {
                var first = gex.getDetails().getErrors().get(0);
                String reason = first.getReason();
                String msg = first.getMessage();
                if (reason != null && msg != null) {
                    return sanitizeErrorMessage(reason + ": " + msg);
                }
            }
            if (gex.getDetails().getMessage() != null) {
                return sanitizeErrorMessage(gex.getDetails().getMessage());
            }
        }
        return sanitizeErrorMessage(gex.getStatusMessage());
    }

    private boolean isTransientNetworkError(IOException ex) {
        Throwable curr = ex;
        int depth = 0;
        while (curr != null && depth++ < 8) {
            if (curr instanceof SocketTimeoutException || curr instanceof ConnectException) {
                return true;
            }
            curr = curr.getCause();
        }
        return false;
    }

    private void sleepBackoff(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    private String extractDomain(String email) {
        int at = email != null ? email.indexOf('@') : -1;
        return at >= 0 && at < email.length() - 1 ? email.substring(at + 1) : "unknown";
    }

    private String sanitizeErrorMessage(String msg) {
        if (msg == null || msg.isBlank()) {
            return "no detail";
        }
        String clean = msg.replaceAll("\\s+", " ").trim()
                .replaceAll("(?i)(client_secret|refresh_token|access_token|bearer|secret|password)\\s*[:=]?\\s*\\S+", "$1=[REDACTED]");
        return clean.length() > 220 ? clean.substring(0, 220) + "..." : clean;
    }
}
