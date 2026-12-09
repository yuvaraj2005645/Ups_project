package com.fleetops.service;

import com.fleetops.dto.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.*;
import com.fleetops.repository.DriverRepository;
import com.fleetops.repository.PasswordResetVerificationRepository;
import com.fleetops.repository.UserRepository;
import com.fleetops.security.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private DriverRepository driverRepository;

    @Mock
    private PasswordResetVerificationRepository verificationRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private UserService userService;

    @Mock
    private EmailService emailService;

    @InjectMocks
    private AuthService authService;

    private User activeUser;

    @BeforeEach
    void setUp() {
        activeUser = User.builder()
                .id("USR-101")
                .name("Alex Smith")
                .email("test@fleetops.com")
                .password("$2a$10$encodedpasswordhashhere")
                .role(Role.ADMIN)
                .active(true)
                .createdAt(LocalDateTime.now().minusDays(5))
                .build();
    }

    @Test
    @DisplayName("Login with valid credentials should succeed and return JWT with UserDTO")
    void loginSuccess() {
        LoginRequest req = new LoginRequest("test@fleetops.com", "Password@123");

        when(userRepository.findByEmailIgnoreCase("test@fleetops.com")).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("Password@123", activeUser.getPassword())).thenReturn(true);
        when(jwtUtil.generateToken(activeUser)).thenReturn("mocked.jwt.token.here");

        UserDTO mockDto = UserDTO.builder()
                .id("USR-101")
                .email("test@fleetops.com")
                .role(Role.ADMIN)
                .name("Alex Smith")
                .build();
        when(userService.toDTO(activeUser)).thenReturn(mockDto);

        LoginResponse response = authService.login(req);

        assertNotNull(response);
        assertEquals("mocked.jwt.token.here", response.getToken());
        assertEquals("Alex Smith", response.getUser().getName());
        verify(userRepository).save(activeUser);
        verify(emailService, never()).sendWelcomeEmailAsync(any());
    }

    @Test
    @DisplayName("Login with invalid password should throw BusinessRuleException")
    void loginInvalidPassword() {
        LoginRequest req = new LoginRequest("test@fleetops.com", "WrongPassword");

        when(userRepository.findByEmailIgnoreCase("test@fleetops.com")).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("WrongPassword", activeUser.getPassword())).thenReturn(false);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.login(req));
        assertEquals("Invalid email or password", ex.getMessage());
    }

    @Test
    @DisplayName("Login with non-existent email should throw BusinessRuleException")
    void loginUnknownEmail() {
        LoginRequest req = new LoginRequest("unknown@fleetops.com", "Password@123");

        when(userRepository.findByEmailIgnoreCase("unknown@fleetops.com")).thenReturn(Optional.empty());

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.login(req));
        assertEquals("Invalid email or password", ex.getMessage());
    }

    @Test
    @DisplayName("Login with disabled account should fail")
    void loginDisabledAccount() {
        activeUser.setActive(false);
        LoginRequest req = new LoginRequest("test@fleetops.com", "Password@123");

        when(userRepository.findByEmailIgnoreCase("test@fleetops.com")).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.matches("Password@123", activeUser.getPassword())).thenReturn(true);

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.login(req));
        assertTrue(ex.getMessage().contains("Account is disabled"));
    }

    @Test
    @DisplayName("Registration: Admin registration must be rejected with an error")
    void registerAdminShouldFail() {
        RegisterRequest req = RegisterRequest.builder()
                .name("Fake Admin")
                .email("fakeadmin@fleetops.com")
                .password("Password@123")
                .confirmPassword("Password@123")
                .role(Role.ADMIN)
                .build();

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.register(req));
        assertEquals("Admin registration is not permitted.", ex.getMessage());
        verify(userRepository, never()).save(any());
        verify(emailService, never()).sendRegistrationPendingEmailAsync(any());
    }

    @Test
    @DisplayName("Registration: Duplicate email should display exact message")
    void registerDuplicateEmailShouldFail() {
        RegisterRequest req = RegisterRequest.builder()
                .name("Alex Smith")
                .email("test@fleetops.com")
                .password("Password@123")
                .confirmPassword("Password@123")
                .role(Role.DISPATCHER)
                .build();

        when(userRepository.findByEmailIgnoreCase("test@fleetops.com")).thenReturn(Optional.of(activeUser));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.register(req));
        assertEquals("An account with this email already exists. Please sign in or reset your password.", ex.getMessage());
        verify(userRepository, never()).save(any());
        verify(emailService, never()).sendRegistrationPendingEmailAsync(any());
    }

    @Test
    @DisplayName("Registration: Dispatcher registration succeeds as PENDING with BCrypt hashing and triggers pending email")
    void registerDispatcherSuccess() {
        RegisterRequest req = RegisterRequest.builder()
                .name("New Dispatcher")
                .email("dispatcher.new@fleetops.com")
                .password("SecurePass@123")
                .confirmPassword("SecurePass@123")
                .role(Role.DISPATCHER)
                .build();

        when(userRepository.findByEmailIgnoreCase("dispatcher.new@fleetops.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("SecurePass@123")).thenReturn("$2a$10$hashedpassword");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserDTO mockDto = UserDTO.builder()
                .id("USR-NEW1")
                .name("New Dispatcher")
                .email("dispatcher.new@fleetops.com")
                .role(Role.DISPATCHER)
                .approvalStatus(UserApprovalStatus.PENDING)
                .active(false)
                .build();
        when(userService.toDTO(any(User.class))).thenReturn(mockDto);
        when(emailService.sendRegistrationPendingEmailAsync(any(UserDTO.class)))
                .thenReturn(CompletableFuture.completedFuture(EmailDispatchResult.sent()));

        UserDTO result = authService.register(req);

        assertNotNull(result);
        assertEquals("New Dispatcher", result.getName());
        assertEquals(Role.DISPATCHER, result.getRole());
        assertEquals(UserApprovalStatus.PENDING, result.getApprovalStatus());
        assertFalse(result.isActive());
        assertEquals(Boolean.TRUE, result.getConfirmationEmailSent());
        assertEquals("SENT", result.getConfirmationEmailStatus());
        verify(userRepository).save(any(User.class));
        verify(emailService).sendRegistrationPendingEmailAsync(any(UserDTO.class));
    }

    @Test
    @DisplayName("Registration: When email provider is unavailable, account creation still succeeds and marks email unavailable")
    void registerSucceedsWhenEmailProviderUnavailable() {
        RegisterRequest req = RegisterRequest.builder()
                .name("New Driver")
                .email("driver.new@fleetops.com")
                .password("SecurePass@123")
                .confirmPassword("SecurePass@123")
                .role(Role.DRIVER)
                .build();

        when(userRepository.findByEmailIgnoreCase("driver.new@fleetops.com")).thenReturn(Optional.empty());
        when(driverRepository.findByEmailIgnoreCase("driver.new@fleetops.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("SecurePass@123")).thenReturn("$2a$10$hashedpassword");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserDTO mockDto = UserDTO.builder()
                .id("USR-DRV1")
                .name("New Driver")
                .email("driver.new@fleetops.com")
                .role(Role.DRIVER)
                .approvalStatus(UserApprovalStatus.PENDING)
                .active(false)
                .build();
        when(userService.toDTO(any(User.class))).thenReturn(mockDto);
        when(emailService.sendRegistrationPendingEmailAsync(any(UserDTO.class)))
                .thenReturn(CompletableFuture.completedFuture(EmailDispatchResult.unavailable()));

        UserDTO result = authService.register(req);

        assertNotNull(result);
        assertEquals(Role.DRIVER, result.getRole());
        assertEquals(UserApprovalStatus.PENDING, result.getApprovalStatus());
        assertFalse(result.isActive());
        assertEquals(Boolean.FALSE, result.getConfirmationEmailSent());
        assertEquals("UNAVAILABLE", result.getConfirmationEmailStatus());
        verify(userRepository).save(any(User.class));
        verify(driverRepository).save(any(Driver.class));
    }

    @Test
    @DisplayName("Registration: Invalid password mismatch never sends welcome email")
    void registerInvalidPasswordNeverSendsEmail() {
        RegisterRequest req = RegisterRequest.builder()
                .name("Invalid User")
                .email("invalid@fleetops.com")
                .password("SecurePass@123")
                .confirmPassword("DifferentPass@123")
                .role(Role.DRIVER)
                .build();

        assertThrows(BusinessRuleException.class, () -> authService.register(req));
        verify(userRepository, never()).save(any());
        verify(emailService, never()).sendRegistrationPendingEmailAsync(any());
    }

    @Test
    @DisplayName("Send OTP should prevent account enumeration by returning generic response for unknown email")
    void sendOtpUnknownEmailDoesNotExposeExistence() {
        when(emailService.isConfigured()).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("unknown@domain.com")).thenReturn(Optional.empty());

        String message = authService.sendOtp("unknown@domain.com");

        assertEquals("If an account exists with this email address, a verification code will be sent.", message);
        verify(verificationRepository, never()).save(any());
        verify(emailService, never()).sendOtpEmail(any(), any());
    }

    @Test
    @DisplayName("Send OTP when Gmail API is unconfigured fails uniformly for both unknown and registered emails")
    void sendOtpWhenEmailUnconfiguredDoesNotRevealWhetherEmailExists() {
        when(emailService.isConfigured()).thenReturn(false);

        BusinessRuleException unknownEx = assertThrows(BusinessRuleException.class,
                () -> authService.sendOtp("unknown@domain.com"));
        BusinessRuleException registeredEx = assertThrows(BusinessRuleException.class,
                () -> authService.sendOtp("test@fleetops.com"));

        assertEquals(unknownEx.getMessage(), registeredEx.getMessage());
        assertEquals("Unable to send the verification email right now. Please try again later.", unknownEx.getMessage());
        verify(userRepository, never()).findByEmailIgnoreCase(any());
        verify(emailService, never()).sendOtpEmail(any(), any());
    }

    @Test
    @DisplayName("Send OTP rejects invalid email syntax cleanly")
    void sendOtpInvalidEmailFormatThrowsError() {
        BusinessRuleException ex = assertThrows(BusinessRuleException.class,
                () -> authService.sendOtp("invalid@"));
        assertEquals("Please provide a valid email address.", ex.getMessage());
        verify(emailService, never()).sendOtpEmail(any(), any());
    }

    @Test
    @DisplayName("Send OTP: Enforce 60-second rate limiting cooldown")
    void sendOtpRateLimiting() {
        when(emailService.isConfigured()).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("test@fleetops.com")).thenReturn(Optional.of(activeUser));

        PasswordResetVerification recent = PasswordResetVerification.builder()
                .email("test@fleetops.com")
                .createdAt(LocalDateTime.now().minusSeconds(20))
                .build();

        when(verificationRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc("test@fleetops.com"))
                .thenReturn(Optional.of(recent));

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.sendOtp("test@fleetops.com"));
        assertTrue(ex.getMessage().contains("Please wait"));
        verify(emailService, never()).sendOtpEmail(any(), any());
    }

    @Test
    @DisplayName("Send OTP: When SMTP fails, display appropriate error message and do not pretend it succeeded")
    void sendOtpSmtpFailureThrowsError() {
        when(emailService.isConfigured()).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("test@fleetops.com")).thenReturn(Optional.of(activeUser));
        when(verificationRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc("test@fleetops.com"))
                .thenReturn(Optional.empty());

        doThrow(new BusinessRuleException("Unable to send the verification email right now. Please try again later."))
                .when(emailService).sendOtpEmail(eq("test@fleetops.com"), any());

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.sendOtp("test@fleetops.com"));
        assertEquals("Unable to send the verification email right now. Please try again later.", ex.getMessage());
        verify(verificationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Send OTP for existing email generates secure OTP, sends email, and stores hashed OTP")
    void sendOtpSuccess() {
        when(emailService.isConfigured()).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("test@fleetops.com")).thenReturn(Optional.of(activeUser));
        when(verificationRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc("test@fleetops.com"))
                .thenReturn(Optional.empty());
        when(passwordEncoder.encode(any(String.class))).thenReturn("$2a$10$hashedotp");

        String message = authService.sendOtp("test@fleetops.com");

        assertEquals("If an account exists with this email address, a verification code will be sent.", message);
        verify(verificationRepository).invalidateAllPendingByEmail("test@fleetops.com");
        verify(emailService).sendOtpEmail(eq("test@fleetops.com"), any(String.class));
        verify(verificationRepository).save(any(PasswordResetVerification.class));
    }

    @Test
    @DisplayName("Verify OTP with invalid code tracks failed attempts and shows remaining attempts")
    void verifyOtpInvalidCode() {
        PasswordResetVerification record = PasswordResetVerification.builder()
                .id("PRV-1")
                .email("test@fleetops.com")
                .otpHash("$2a$10$hashedotp")
                .expiresAt(LocalDateTime.now().plusMinutes(5))
                .failedAttempts(0)
                .verified(false)
                .used(false)
                .build();

        when(verificationRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc("test@fleetops.com"))
                .thenReturn(Optional.of(record));
        when(passwordEncoder.matches("999999", "$2a$10$hashedotp")).thenReturn(false);

        VerifyOtpRequest req = VerifyOtpRequest.builder()
                .email("test@fleetops.com")
                .otp("999999")
                .build();

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.verifyOtp(req));
        assertTrue(ex.getMessage().contains("Invalid OTP. 4 attempt(s) remaining."));
        assertEquals(1, record.getFailedAttempts());
        verify(verificationRepository).save(record);
    }

    @Test
    @DisplayName("Verify OTP with 5 failed attempts invalidates the record")
    void verifyOtpBruteForceLockout() {
        PasswordResetVerification record = PasswordResetVerification.builder()
                .id("PRV-1")
                .email("test@fleetops.com")
                .otpHash("$2a$10$hashedotp")
                .expiresAt(LocalDateTime.now().plusMinutes(5))
                .failedAttempts(4)
                .verified(false)
                .used(false)
                .build();

        when(verificationRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc("test@fleetops.com"))
                .thenReturn(Optional.of(record));
        when(passwordEncoder.matches("999999", "$2a$10$hashedotp")).thenReturn(false);

        VerifyOtpRequest req = VerifyOtpRequest.builder()
                .email("test@fleetops.com")
                .otp("999999")
                .build();

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.verifyOtp(req));
        assertTrue(ex.getMessage().contains("Too many incorrect attempts"));
        assertTrue(record.isUsed());
        verify(verificationRepository).save(record);
    }

    @Test
    @DisplayName("Verify OTP with expired code should fail and mark as used")
    void verifyOtpExpiredCode() {
        PasswordResetVerification record = PasswordResetVerification.builder()
                .id("PRV-1")
                .email("test@fleetops.com")
                .otpHash("$2a$10$hashedotp")
                .expiresAt(LocalDateTime.now().minusSeconds(10))
                .failedAttempts(0)
                .verified(false)
                .used(false)
                .build();

        when(verificationRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc("test@fleetops.com"))
                .thenReturn(Optional.of(record));

        VerifyOtpRequest req = VerifyOtpRequest.builder()
                .email("test@fleetops.com")
                .otp("123456")
                .build();

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.verifyOtp(req));
        assertEquals("OTP expired. Please request a new OTP.", ex.getMessage());
        assertTrue(record.isUsed());
        verify(verificationRepository).save(record);
    }

    @Test
    @DisplayName("Verify OTP with valid code marks verified and issues hashed reset token")
    void verifyOtpSuccess() {
        PasswordResetVerification record = PasswordResetVerification.builder()
                .id("PRV-1")
                .email("test@fleetops.com")
                .otpHash("$2a$10$hashedotp")
                .expiresAt(LocalDateTime.now().plusMinutes(4))
                .failedAttempts(0)
                .verified(false)
                .used(false)
                .build();

        when(verificationRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc("test@fleetops.com"))
                .thenReturn(Optional.of(record));
        when(passwordEncoder.matches("654321", "$2a$10$hashedotp")).thenReturn(true);
        when(passwordEncoder.encode(any(String.class))).thenReturn("$2a$10$hashedresettoken");

        VerifyOtpRequest req = VerifyOtpRequest.builder()
                .email("test@fleetops.com")
                .otp("654321")
                .build();

        VerifyOtpResponse resp = authService.verifyOtp(req);

        assertNotNull(resp);
        assertNotNull(resp.getResetToken());
        assertEquals("test@fleetops.com", resp.getEmail());
        assertTrue(record.isVerified());
        assertNotNull(record.getResetTokenHash());
        assertNotNull(record.getResetTokenExpiresAt());
        verify(verificationRepository).save(record);
    }

    @Test
    @DisplayName("ResetPassword with valid token successfully updates password and invalidates token")
    void resetPasswordSuccess() {
        PasswordResetVerification record = PasswordResetVerification.builder()
                .id("PRV-1")
                .email("test@fleetops.com")
                .verified(true)
                .resetTokenHash("$2a$10$hashedresettoken")
                .resetTokenExpiresAt(LocalDateTime.now().plusMinutes(10))
                .used(false)
                .build();

        when(verificationRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc("test@fleetops.com"))
                .thenReturn(Optional.of(record));
        when(passwordEncoder.matches("valid-raw-token", "$2a$10$hashedresettoken")).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("test@fleetops.com")).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.encode("NewSecurePassword@123")).thenReturn("$2a$10$newhashedpassword");

        ResetPasswordRequest req = ResetPasswordRequest.builder()
                .email("test@fleetops.com")
                .token("valid-raw-token")
                .newPassword("NewSecurePassword@123")
                .confirmPassword("NewSecurePassword@123")
                .build();

        String result = authService.resetPassword(req);

        assertEquals("Password updated successfully. Please sign in using your new password.", result);
        assertEquals("$2a$10$newhashedpassword", activeUser.getPassword());
        assertTrue(record.isUsed());
        verify(userRepository).save(activeUser);
        verify(verificationRepository).save(record);
    }

    @Test
    @DisplayName("ResetPassword triggers security confirmation email when AccountSecurityService is wired")
    void resetPasswordNotifiesSecurityEmail() {
        AccountSecurityService securityService = mock(AccountSecurityService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(authService, "accountSecurityService", securityService);

        PasswordResetVerification record = PasswordResetVerification.builder()
                .id("PRV-2")
                .email("test@fleetops.com")
                .verified(true)
                .resetTokenHash("$2a$10$hashedresettoken")
                .resetTokenExpiresAt(LocalDateTime.now().plusMinutes(10))
                .used(false)
                .build();

        when(verificationRepository.findTopByEmailIgnoreCaseAndUsedFalseOrderByCreatedAtDesc("test@fleetops.com"))
                .thenReturn(Optional.of(record));
        when(passwordEncoder.matches("valid-raw-token", "$2a$10$hashedresettoken")).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("test@fleetops.com")).thenReturn(Optional.of(activeUser));
        when(passwordEncoder.encode("NewSecurePassword@123")).thenReturn("$2a$10$newhashedpassword");

        ResetPasswordRequest req = ResetPasswordRequest.builder()
                .email("test@fleetops.com")
                .token("valid-raw-token")
                .newPassword("NewSecurePassword@123")
                .confirmPassword("NewSecurePassword@123")
                .build();

        authService.resetPassword(req);

        verify(securityService).revokeAllUserSessions("USR-101");
        verify(securityService).notifySecurityEmailIfEnabled(eq(activeUser), eq("Password Reset Completed"), anyString());
    }

    @Test
    @DisplayName("ResetPassword with mismatched passwords should fail")
    void resetPasswordMismatchedPasswords() {
        ResetPasswordRequest req = ResetPasswordRequest.builder()
                .email("test@fleetops.com")
                .token("valid-token")
                .newPassword("NewSecurePassword@123")
                .confirmPassword("DifferentPassword@123")
                .build();

        BusinessRuleException ex = assertThrows(BusinessRuleException.class, () -> authService.resetPassword(req));
        assertEquals("Passwords do not match.", ex.getMessage());
    }
}
