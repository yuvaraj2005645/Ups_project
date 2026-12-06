package com.fleetops.controller;

import com.fleetops.dto.*;
import com.fleetops.dto.AccountSecurityDtos.*;
import com.fleetops.security.JwtUtil;
import com.fleetops.service.AccountSecurityService;
import com.fleetops.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Autowired(required = false)
    private AccountSecurityService accountSecurityService;

    @Autowired(required = false)
    private JwtUtil jwtUtil;

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        LoginResponse response = authService.login(request, httpRequest);
        String msg = response.isTwoFactorRequired()
                ? (response.getMessage() != null ? response.getMessage() : "Two-factor verification required")
                : "Login successful";
        return ResponseEntity.ok(ApiResponse.ok(msg, response));
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserDTO>> register(@Valid @RequestBody RegisterRequest request) {
        UserDTO response = authService.register(request);
        String message = buildRegistrationResponseMessage(response);
        return ResponseEntity.ok(ApiResponse.ok(message, response));
    }

    private String buildRegistrationResponseMessage(UserDTO response) {
        if (response == null || response.getConfirmationEmailStatus() == null) {
            return "Registration successful! Your account has been created and is waiting for Admin approval.";
        }
        return switch (response.getConfirmationEmailStatus()) {
            case "SENT" -> "Registration successful! Your account is awaiting Admin approval, and an email confirmation has been sent to your registered email address.";
            case "QUEUED" -> "Registration successful! Your account is awaiting Admin approval, and an email confirmation has been queued for delivery.";
            case "UNAVAILABLE", "FAILED" -> "Registration successful! Your account is awaiting Admin approval, though the confirmation email could not be sent right now.";
            default -> "Registration successful! Your account is waiting for Admin approval.";
        };
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        String msg = authService.sendOtp(request.getEmail());
        return ResponseEntity.ok(ApiResponse.ok(msg, null));
    }

    @PostMapping("/verify-otp")
    public ResponseEntity<ApiResponse<VerifyOtpResponse>> verifyOtp(@Valid @RequestBody VerifyOtpRequest request) {
        VerifyOtpResponse response = authService.verifyOtp(request);
        return ResponseEntity.ok(ApiResponse.ok(response.getMessage(), response));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<ApiResponse<String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        String msg = authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.ok(msg, null));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserDTO>> getCurrentUser(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        UserDTO user = authService.getCurrentUser(userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok(user));
    }

    @GetMapping("/profile")
    public ResponseEntity<ApiResponse<UserDTO>> getOwnProfile(@AuthenticationPrincipal UserDetails userDetails) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        UserDTO user = authService.getCurrentUser(userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok(user));
    }

    @RequestMapping(value = "/change-password", method = {RequestMethod.POST, RequestMethod.PUT})
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        authService.changePassword(userDetails.getUsername(), request.getCurrentPassword(), request.getNewPassword());
        return ResponseEntity.ok(ApiResponse.ok("Password updated successfully", null));
    }

    @PutMapping("/profile")
    public ResponseEntity<ApiResponse<UserDTO>> updateOwnProfile(
            @Valid @RequestBody UpdateUserRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        UserDTO updated = authService.updateProfile(userDetails.getUsername(), request);
        return ResponseEntity.ok(ApiResponse.ok("Profile updated successfully", updated));
    }

    @PutMapping("/onboarding")
    public ResponseEntity<ApiResponse<UserDTO>> updateOnboardingStatus(
            @RequestBody(required = false) java.util.Map<String, Boolean> payload,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        boolean completed = payload == null || !Boolean.FALSE.equals(payload.get("completed"));
        UserDTO updated = authService.updateOnboardingStatus(userDetails.getUsername(), completed);
        return ResponseEntity.ok(ApiResponse.ok(
                completed ? "Onboarding guide marked as completed" : "Onboarding walkthrough restarted",
                updated));
    }

    @GetMapping("/login-history")
    public ResponseEntity<ApiResponse<List<LoginHistoryItemDto>>> getLoginHistory(
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest request
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        SessionActivityResponse activity = accountSecurityService.getSessionActivity(
                userDetails.getUsername(), extractSessionId(request));
        return ResponseEntity.ok(ApiResponse.ok(activity.getRecentLoginHistory()));
    }

    @GetMapping("/sessions")
    public ResponseEntity<ApiResponse<SessionActivityResponse>> getSessions(
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest request
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        SessionActivityResponse activity = accountSecurityService.getSessionActivity(
                userDetails.getUsername(), extractSessionId(request));
        return ResponseEntity.ok(ApiResponse.ok(activity));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest request
    ) {
        if (userDetails != null && accountSecurityService != null) {
            accountSecurityService.logoutCurrentSession(
                    userDetails.getUsername(), extractSessionId(request));
        }
        return ResponseEntity.ok(ApiResponse.ok("Signed out successfully", null));
    }

    @PostMapping("/logout-other-sessions")
    public ResponseEntity<ApiResponse<LogoutOtherSessionsResponse>> logoutOtherSessions(
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest request
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        LogoutOtherSessionsResponse result = accountSecurityService.logoutOtherSessions(
                userDetails.getUsername(), extractSessionId(request));
        return ResponseEntity.ok(ApiResponse.ok(result.getMessage(), result));
    }

    @GetMapping("/notification-preferences")
    public ResponseEntity<ApiResponse<NotificationPreferencesDto>> getNotificationPreferences(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        return ResponseEntity.ok(ApiResponse.ok(
                accountSecurityService.getNotificationPreferences(userDetails.getUsername())));
    }

    @PutMapping("/notification-preferences")
    public ResponseEntity<ApiResponse<NotificationPreferencesDto>> updateNotificationPreferences(
            @Valid @RequestBody NotificationPreferencesDto request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        NotificationPreferencesDto updated = accountSecurityService.updateNotificationPreferences(
                userDetails.getUsername(), request);
        return ResponseEntity.ok(ApiResponse.ok("Notification preferences updated", updated));
    }

    @GetMapping("/2fa/status")
    public ResponseEntity<ApiResponse<TwoFactorStatusDto>> getTwoFactorStatus(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        return ResponseEntity.ok(ApiResponse.ok(accountSecurityService.getTwoFactorStatus(userDetails.getUsername())));
    }

    @PostMapping("/2fa/setup")
    public ResponseEntity<ApiResponse<TwoFactorSetupResponse>> setupTwoFactor(
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        TwoFactorSetupResponse response = accountSecurityService.initiateTwoFactorSetup(userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.ok(response.getMessage(), response));
    }

    @PostMapping("/2fa/verify")
    public ResponseEntity<ApiResponse<TwoFactorStatusDto>> verifyTwoFactor(
            @Valid @RequestBody TwoFactorVerifyRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        TwoFactorStatusDto status = accountSecurityService.verifyAndEnableTwoFactor(
                userDetails.getUsername(), request.getOtp());
        return ResponseEntity.ok(ApiResponse.ok("Two-Factor Authentication enabled successfully", status));
    }

    @PostMapping("/2fa/disable")
    public ResponseEntity<ApiResponse<TwoFactorStatusDto>> disableTwoFactor(
            @Valid @RequestBody TwoFactorDisableRequest request,
            @AuthenticationPrincipal UserDetails userDetails
    ) {
        if (userDetails == null) {
            return ResponseEntity.status(401).body(ApiResponse.error("Unauthorized"));
        }
        TwoFactorStatusDto status = accountSecurityService.disableTwoFactor(
                userDetails.getUsername(), request.getCurrentPassword());
        return ResponseEntity.ok(ApiResponse.ok("Two-Factor Authentication disabled", status));
    }

    private String extractSessionId(HttpServletRequest request) {
        if (request == null || jwtUtil == null) return null;
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) return null;
        String token = authHeader.substring(7);
        try {
            return jwtUtil.extractSessionId(token);
        } catch (Exception ignored) {
            return null;
        }
    }
}
