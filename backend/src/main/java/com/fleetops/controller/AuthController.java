package com.fleetops.controller;

import com.fleetops.dto.*;
import com.fleetops.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<LoginResponse>> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.login(request);
        return ResponseEntity.ok(ApiResponse.ok("Login successful", response));
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<UserDTO>> register(@Valid @RequestBody RegisterRequest request) {
        UserDTO response = authService.register(request);
        String message = buildRegistrationResponseMessage(response);
        return ResponseEntity.ok(ApiResponse.ok(message, response));
    }

    private String buildRegistrationResponseMessage(UserDTO response) {
        if (response == null || response.getConfirmationEmailStatus() == null) {
            return "Your account has been created successfully. Please sign in with your new credentials.";
        }
        return switch (response.getConfirmationEmailStatus()) {
            case "SENT" -> "Your account has been created successfully. A confirmation email has been sent to your registered email address.";
            case "QUEUED" -> "Your account has been created successfully. A confirmation email has been queued for delivery to your registered email address.";
            case "UNAVAILABLE", "FAILED" -> "Your account has been created successfully, though the confirmation email could not be sent right now. Please sign in with your credentials.";
            default -> "Your account has been created successfully. Please sign in with your new credentials.";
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
}
