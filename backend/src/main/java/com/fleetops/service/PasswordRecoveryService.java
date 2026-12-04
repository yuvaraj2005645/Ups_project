package com.fleetops.service;

import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.User;
import com.fleetops.repository.InMemoryDataStore;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class PasswordRecoveryService {
    private static final long CODE_TTL_SECONDS = 600;
    private static final long RESET_TTL_SECONDS = 600;
    private final InMemoryDataStore dataStore;
    private final JavaMailSender mailSender;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, CodeEntry> codes = new ConcurrentHashMap<>();
    private final Map<String, ResetEntry> resetTokens = new ConcurrentHashMap<>();

    @Value("${fleetops.mail-from:}")
    private String mailFrom;

    public String sendCode(String rawEmail) {
        String email = rawEmail.trim().toLowerCase();
        User user = dataStore.findUserByEmail(email).orElse(null);
        // Keep the response generic so account existence is not disclosed.
        if (user == null) return "If an account exists for that email, a verification code has been sent.";

        String code = String.format("%06d", random.nextInt(1_000_000));
        codes.put(email, new CodeEntry(code, Instant.now().plusSeconds(CODE_TTL_SECONDS), 0));
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(user.getEmail());
        if (mailFrom != null && !mailFrom.isBlank()) message.setFrom(mailFrom);
        message.setSubject("FleetOps password reset code");
        message.setText("Your FleetOps password reset code is " + code + ". It expires in 10 minutes. If you did not request this, ignore this email.");
        mailSender.send(message);
        return "If an account exists for that email, a verification code has been sent.";
    }

    public String verifyCode(String rawEmail, String code) {
        String email = rawEmail.trim().toLowerCase();
        CodeEntry entry = codes.get(email);
        if (entry == null || Instant.now().isAfter(entry.expiresAt()) || entry.attempts() >= 5 || !entry.code().equals(code)) {
            if (entry != null) codes.put(email, new CodeEntry(entry.code(), entry.expiresAt(), entry.attempts() + 1));
            throw new BusinessRuleException("The verification code is invalid or expired.");
        }
        codes.remove(email);
        String token = UUID.randomUUID().toString();
        resetTokens.put(token, new ResetEntry(email, Instant.now().plusSeconds(RESET_TTL_SECONDS)));
        return token;
    }

    public void resetPassword(String rawEmail, String token, String newPassword) {
        String email = rawEmail.trim().toLowerCase();
        ResetEntry entry = resetTokens.remove(token);
        if (entry == null || !entry.email().equals(email) || Instant.now().isAfter(entry.expiresAt())) {
            throw new BusinessRuleException("The reset session is invalid or expired. Request a new code.");
        }
        User user = dataStore.findUserByEmail(email)
                .orElseThrow(() -> new BusinessRuleException("The reset session is invalid or expired. Request a new code."));
        user.setPassword(passwordEncoder.encode(newPassword));
        dataStore.saveUser(user);
    }

    private record CodeEntry(String code, Instant expiresAt, int attempts) {}
    private record ResetEntry(String email, Instant expiresAt) {}
}
