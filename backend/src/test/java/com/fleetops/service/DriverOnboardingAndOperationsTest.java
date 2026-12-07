package com.fleetops.service;

import com.fleetops.dto.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DriverOnboardingAndOperationsTest {

    @Mock private UserRepository userRepository;
    @Mock private DriverRepository driverRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private ShipmentRepository shipmentRepository;
    @Mock private NotificationService notificationService;
    @Mock private AuditLogService auditLogService;
    @Mock private VehicleInspectionRepository inspectionRepository;
    @Mock private BreakdownReportRepository breakdownRepository;
    @Mock private TripLogRepository tripLogRepository;
    @Mock private DeliveryRepository deliveryRepository;
    @Mock private EmailService emailService;
    @Mock private PasswordResetVerificationRepository passwordResetVerificationRepository;
    @Mock private UserService userService;
    @Mock private com.fleetops.security.JwtUtil jwtUtil;

    private AuthService authService;
    private DriverService driverService;
    private DriverOperationsService driverOperationsService;

    @BeforeEach
    void setUp() {
        driverService = new DriverService(driverRepository, shipmentRepository);
        ReflectionTestUtils.setField(driverService, "userRepository", userRepository);
        ReflectionTestUtils.setField(driverService, "notificationService", notificationService);
        ReflectionTestUtils.setField(driverService, "auditLogService", auditLogService);
        ReflectionTestUtils.setField(driverService, "deliveryRepository", deliveryRepository);

        authService = new AuthService(
                userRepository, driverRepository, passwordResetVerificationRepository,
                passwordEncoder, jwtUtil, userService, emailService
        );

        driverOperationsService = new DriverOperationsService(
                driverService, inspectionRepository, breakdownRepository,
                tripLogRepository, deliveryRepository, notificationService, auditLogService
        );
    }

    @Test
    void stage1DriverRegistrationCreatesProfileIncompleteWithoutFakeLicense() {
        when(userRepository.findByEmailIgnoreCase("newdriver@fleetops.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("Secret123!")).thenReturn("encoded-pw");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userService.toDTO(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            return UserDTO.builder().id(u.getId()).name(u.getName()).email(u.getEmail()).role(u.getRole()).build();
        });

        RegisterRequest req = RegisterRequest.builder()
                .name("Arjun Kumar")
                .email("newdriver@fleetops.com")
                .phone("+91 9876543210")
                .password("Secret123!")
                .confirmPassword("Secret123!")
                .role(Role.DRIVER)
                .build();

        authService.register(req);

        ArgumentCaptor<Driver> driverCaptor = ArgumentCaptor.forClass(Driver.class);
        verify(driverRepository).save(driverCaptor.capture());
        Driver savedDriver = driverCaptor.getValue();

        assertNull(savedDriver.getLicenseNumber(), "Stage 1 must not generate fake LIC-... values");
        assertNull(savedDriver.getLicenseExpiry(), "Stage 1 must not fabricate expiry date");
        assertEquals(DriverVerificationStatus.PROFILE_INCOMPLETE, savedDriver.getVerificationStatus());
        assertEquals("+91 9876543210", savedDriver.getPhone());
        assertEquals(0.0, savedDriver.getPerformanceRating());
    }

    @Test
    void stage2CredentialSubmissionTransitionsToPendingVerificationAndAdminCanVerifyOrReject() {
        Driver driver = Driver.builder()
                .id("DR-NEW1")
                .userId("USR-NEW1")
                .name("Arjun Kumar")
                .email("newdriver@fleetops.com")
                .phone("+91 9876543210")
                .verificationStatus(DriverVerificationStatus.PROFILE_INCOMPLETE)
                .status(DriverStatus.INACTIVE)
                .build();

        when(driverRepository.findById("DR-NEW1")).thenReturn(Optional.of(driver));
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateMyProfileRequest submitReq = UpdateMyProfileRequest.builder()
                .licenseNumber("tn-01-20240011")
                .licenseType("LMV / HMV")
                .licenseExpiry(LocalDate.now().plusYears(3))
                .experienceYears(5)
                .address("12 Anna Salai")
                .city("Chennai")
                .emergencyContact("+91 9876500000")
                .licenseDocumentData("data:image/png;base64,iVBORw0KGgo=")
                .licenseDocumentName("dl-front.png")
                .licenseDocumentType("image/png")
                .submitForVerification(true)
                .build();

        Driver submitted = driverService.updateMyProfile("DR-NEW1", submitReq);
        assertEquals(DriverVerificationStatus.PENDING_VERIFICATION, submitted.getVerificationStatus());
        assertEquals("TN-01-20240011", submitted.getLicenseNumber());
        verify(notificationService).addNotification(eq(NotificationType.DRIVER_VERIFICATION), any(), any(), eq("DR-NEW1"), isNull());

        Driver verified = driverService.verifyDriver("DR-NEW1",
                VerifyDriverRequest.builder().status(DriverVerificationStatus.VERIFIED).build(),
                "admin@fleetops.com");

        assertEquals(DriverVerificationStatus.VERIFIED, verified.getVerificationStatus());
        assertEquals(DriverStatus.AVAILABLE, verified.getStatus());
        assertNotNull(verified.getVerifiedAt());
        verify(notificationService).addNotification(eq(NotificationType.DRIVER_ACCOUNT_STATUS), eq("Account Verified"), any(), eq("DR-NEW1"), eq("USR-NEW1"));
    }

    @Test
    void failedPreTripInspectionNotifiesDispatchAndTripLogValidatesOdometer() {
        Driver driver = Driver.builder()
                .id("DR-01")
                .name("Rajesh")
                .email("driver@fleetops.com")
                .vehicleId("VH-01")
                .build();

        when(driverRepository.findByEmailIgnoreCase("driver@fleetops.com")).thenReturn(Optional.of(driver));
        when(inspectionRepository.save(any(VehicleInspection.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tripLogRepository.save(any(TripLog.class))).thenAnswer(inv -> inv.getArgument(0));

        VehicleInspection inspection = driverOperationsService.submitInspection("driver@fleetops.com",
                DriverOperationsDtos.CreateInspectionRequest.builder()
                        .routeId("RT-01")
                        .tyresStatus(InspectionItemStatus.PASS)
                        .brakesStatus(InspectionItemStatus.FAILED)
                        .headlightsStatus(InspectionItemStatus.PASS)
                        .indicatorsStatus(InspectionItemStatus.PASS)
                        .fuelLevelStatus(InspectionItemStatus.PASS)
                        .mirrorsStatus(InspectionItemStatus.PASS)
                        .vehicleConditionStatus(InspectionItemStatus.PASS)
                        .documentsStatus(InspectionItemStatus.PASS)
                        .notes("Brake pad warning light")
                        .build());

        assertEquals(InspectionItemStatus.FAILED, inspection.getOverallStatus());
        verify(notificationService).addNotification(eq(NotificationType.INSPECTION_FAILED), any(), any(), eq(inspection.getId()), isNull());

        assertThrows(BusinessRuleException.class, () -> driverOperationsService.createTripLog("driver@fleetops.com",
                DriverOperationsDtos.CreateTripLogRequest.builder()
                        .routeId("RT-01")
                        .startOdometerKm(1200.0)
                        .endOdometerKm(1190.0)
                        .build()));

        TripLog validLog = driverOperationsService.createTripLog("driver@fleetops.com",
                DriverOperationsDtos.CreateTripLogRequest.builder()
                        .routeId("RT-01")
                        .startOdometerKm(1200.0)
                        .endOdometerKm(1285.5)
                        .fuelQuantityLiters(12.0)
                        .fuelExpense(1150.0)
                        .build());
        assertEquals(85.5, validLog.getDistanceTravelledKm());
    }
}
