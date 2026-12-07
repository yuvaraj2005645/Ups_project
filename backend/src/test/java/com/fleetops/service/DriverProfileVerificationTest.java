package com.fleetops.service;

import com.fleetops.dto.UpdateMyProfileRequest;
import com.fleetops.dto.VerifyDriverRequest;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DriverProfileVerificationTest {

    private DriverRepository driverRepository;
    private ShipmentRepository shipmentRepository;
    private UserRepository userRepository;
    private NotificationRepository notificationRepository;
    private NotificationService notificationService;
    private AuditLogService auditLogService;
    private DriverService driverService;

    private final Map<String, Driver> driversById = new LinkedHashMap<>();
    private final Map<String, User> usersById = new LinkedHashMap<>();
    private final List<Notification> savedNotifications = new ArrayList<>();

    private static final String VALID_PNG_DATA_URL = "data:image/png;base64,"
            + Base64.getEncoder().encodeToString(new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
    private static final String VALID_JPEG_DATA_URL = "data:image/jpeg;base64,"
            + Base64.getEncoder().encodeToString(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0});
    private static final String VALID_PDF_DATA_URL = "data:application/pdf;base64,"
            + Base64.getEncoder().encodeToString("%PDF-1.4\n1 0 obj\n<<>>\nendobj".getBytes(StandardCharsets.UTF_8));

    @BeforeEach
    void setUp() {
        driverRepository = mock(DriverRepository.class);
        shipmentRepository = mock(ShipmentRepository.class);
        userRepository = mock(UserRepository.class);
        notificationRepository = mock(NotificationRepository.class);
        auditLogService = mock(AuditLogService.class);

        notificationService = new NotificationService(notificationRepository);
        org.springframework.test.util.ReflectionTestUtils.setField(notificationService, "userRepository", userRepository);

        driverService = new DriverService(driverRepository, shipmentRepository);
        org.springframework.test.util.ReflectionTestUtils.setField(driverService, "userRepository", userRepository);
        org.springframework.test.util.ReflectionTestUtils.setField(driverService, "notificationService", notificationService);
        org.springframework.test.util.ReflectionTestUtils.setField(driverService, "auditLogService", auditLogService);

        User driver1User = User.builder()
                .id("USR-D1")
                .name("Driver One")
                .email("driver1@fleetops.com")
                .role(Role.DRIVER)
                .active(true)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .build();
        User driver2User = User.builder()
                .id("USR-D2")
                .name("Driver Two")
                .email("driver2@fleetops.com")
                .role(Role.DRIVER)
                .active(true)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .build();
        User adminUser = User.builder()
                .id("USR-ADM")
                .name("Super Admin")
                .email("admin@fleetops.com")
                .role(Role.SUPER_ADMIN)
                .active(true)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .build();
        usersById.put(driver1User.getId(), driver1User);
        usersById.put(driver2User.getId(), driver2User);
        usersById.put(adminUser.getId(), adminUser);

        Driver d1 = Driver.builder()
                .id("DR-1")
                .userId("USR-D1")
                .name("Driver One")
                .email("driver1@fleetops.com")
                .verificationStatus(DriverVerificationStatus.PROFILE_INCOMPLETE)
                .status(DriverStatus.INACTIVE)
                .build();
        Driver d2 = Driver.builder()
                .id("DR-2")
                .userId("USR-D2")
                .name("Driver Two")
                .email("driver2@fleetops.com")
                .licenseNumber("TN-99-EXISTING")
                .licenseType("HMV")
                .licenseExpiry(LocalDate.now().plusYears(2))
                .verificationStatus(DriverVerificationStatus.VERIFIED)
                .status(DriverStatus.AVAILABLE)
                .build();
        driversById.put(d1.getId(), d1);
        driversById.put(d2.getId(), d2);

        when(driverRepository.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(driversById.get(inv.getArgument(0))));
        when(driverRepository.findByUserId(anyString())).thenAnswer(inv -> {
            String uid = inv.getArgument(0);
            return driversById.values().stream().filter(d -> uid.equals(d.getUserId())).findFirst();
        });
        when(driverRepository.findByEmailIgnoreCase(anyString())).thenAnswer(inv -> {
            String em = inv.getArgument(0);
            return driversById.values().stream().filter(d -> d.getEmail().equalsIgnoreCase(em)).findFirst();
        });
        when(driverRepository.findByLicenseNumberIgnoreCase(anyString())).thenAnswer(inv -> {
            String lic = inv.getArgument(0);
            return driversById.values().stream()
                    .filter(d -> d.getLicenseNumber() != null && d.getLicenseNumber().equalsIgnoreCase(lic))
                    .findFirst();
        });
        when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> {
            Driver d = inv.getArgument(0);
            driversById.put(d.getId(), d);
            return d;
        });

        when(userRepository.findById(anyString())).thenAnswer(inv -> Optional.ofNullable(usersById.get(inv.getArgument(0))));
        when(userRepository.findByEmailIgnoreCase(anyString())).thenAnswer(inv -> {
            String em = inv.getArgument(0);
            return usersById.values().stream().filter(u -> u.getEmail().equalsIgnoreCase(em)).findFirst();
        });
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        when(notificationRepository.findByCreatedAtAfter(any())).thenReturn(List.of());
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            savedNotifications.add(n);
            return n;
        });
        when(notificationRepository.findVisibleToUser(anyString(), anyString())).thenAnswer(inv -> {
            String uid = inv.getArgument(0);
            return savedNotifications.stream()
                    .filter(n -> n.getUserId() == null || uid.equalsIgnoreCase(n.getUserId()))
                    .toList();
        });
    }

    @Test
    void firstTimeSubmissionUpdateRejectionResubmissionAndApprovalFlow() {
        UpdateMyProfileRequest firstSubmit = UpdateMyProfileRequest.builder()
                .name("Driver One Updated")
                .phone("+91 9876543210")
                .address("42 Mount Road, Guindy")
                .city("Chennai")
                .emergencyContact("+91 9876500000")
                .licenseNumber("tn-01-20260001")
                .licenseType("LMV / HMV")
                .licenseExpiry(LocalDate.now().plusYears(3))
                .experienceYears(6)
                .licenseDocumentData(VALID_PDF_DATA_URL)
                .licenseDocumentName("driving-license.pdf")
                .licenseDocumentType("application/pdf")
                .profilePhotoData(VALID_JPEG_DATA_URL)
                .submitForVerification(true)
                .build();

        Driver submitted = driverService.updateMyProfile("DR-1", firstSubmit);
        assertEquals("DR-1", submitted.getId());
        assertEquals(2, driversById.size(), "Must update existing Driver record without inserting duplicates");
        assertEquals(DriverVerificationStatus.PENDING_VERIFICATION, submitted.getVerificationStatus());
        assertEquals("TN-01-20260001", submitted.getLicenseNumber());
        assertEquals("driving-license.pdf", submitted.getLicenseDocumentName());

        // Admin receives DRIVER_VERIFICATION notification, drivers do not
        List<Notification> adminNotifs = notificationService.getAll("admin@fleetops.com");
        assertTrue(adminNotifs.stream().anyMatch(n -> n.getType() == NotificationType.DRIVER_VERIFICATION));
        assertTrue(notificationService.getAll("driver1@fleetops.com").stream()
                .noneMatch(n -> n.getType() == NotificationType.DRIVER_VERIFICATION));

        // Repeated identical submission while PENDING_VERIFICATION is rejected
        BusinessRuleException repeatEx = assertThrows(BusinessRuleException.class,
                () -> driverService.updateMyProfile("DR-1", firstSubmit));
        assertTrue(repeatEx.getMessage().toLowerCase().contains("already submitted"));

        // Admin rejects with remarks -> driver receives Rejection notification
        Driver rejected = driverService.verifyDriver("DR-1",
                VerifyDriverRequest.builder()
                        .status(DriverVerificationStatus.REJECTED)
                        .rejectionReason("Scan corner cut off")
                        .build(),
                "admin@fleetops.com");
        assertEquals(DriverVerificationStatus.REJECTED, rejected.getVerificationStatus());
        assertEquals("Scan corner cut off", rejected.getRejectionReason());
        assertTrue(notificationService.getAll("driver1@fleetops.com").stream()
                .anyMatch(n -> n.getType() == NotificationType.DRIVER_ACCOUNT_STATUS
                        && n.getTitle().equals("Verification Rejected")
                        && n.getMessage().contains("Scan corner cut off")));

        // Admin cannot review REJECTED driver again until driver resubmits credentials
        BusinessRuleException rejectedReviewEx = assertThrows(BusinessRuleException.class, () ->
                driverService.verifyDriver("DR-1",
                        VerifyDriverRequest.builder().status(DriverVerificationStatus.VERIFIED).build(),
                        "admin@fleetops.com"));
        assertTrue(rejectedReviewEx.getMessage().toLowerCase().contains("resubmit"));

        // Driver updates document (PNG) and resubmits cleanly -> PENDING_VERIFICATION -> Admin approves
        UpdateMyProfileRequest resubmit = UpdateMyProfileRequest.builder()
                .name("Driver One Updated")
                .phone("+91 9876543210")
                .licenseNumber("TN-01-20260001")
                .licenseType("LMV / HMV")
                .licenseExpiry(LocalDate.now().plusYears(3))
                .licenseDocumentData(VALID_PNG_DATA_URL)
                .licenseDocumentName("dl-clear.png")
                .licenseDocumentType("image/png")
                .submitForVerification(true)
                .build();
        Driver resubmitted = driverService.updateMyProfile("DR-1", resubmit);
        assertEquals(DriverVerificationStatus.PENDING_VERIFICATION, resubmitted.getVerificationStatus());
        assertNull(resubmitted.getRejectionReason());

        Driver verified = driverService.verifyDriver("DR-1",
                VerifyDriverRequest.builder().status(DriverVerificationStatus.VERIFIED).build(),
                "admin@fleetops.com");
        assertEquals(DriverVerificationStatus.VERIFIED, verified.getVerificationStatus());
        assertEquals(DriverStatus.AVAILABLE, verified.getStatus());
        assertNotNull(verified.getVerifiedAt());
        assertEquals("Super Admin (admin@fleetops.com)", verified.getVerifiedBy());

        // Second admin attempt on already VERIFIED driver fails and creates no duplicate notification
        BusinessRuleException duplicateApproveEx = assertThrows(BusinessRuleException.class, () ->
                driverService.verifyDriver("DR-1",
                        VerifyDriverRequest.builder().status(DriverVerificationStatus.VERIFIED).build(),
                        "admin@fleetops.com"));
        assertTrue(duplicateApproveEx.getMessage().toLowerCase().contains("already verified"));
        assertEquals(1L, savedNotifications.stream()
                .filter(n -> "Account Verified".equals(n.getTitle()) && "DR-1".equals(n.getRelatedId()))
                .count());

        assertTrue(notificationService.getAll("driver1@fleetops.com").stream()
                .anyMatch(n -> n.getType() == NotificationType.DRIVER_ACCOUNT_STATUS
                        && n.getTitle().equals("Account Verified")));
    }

    @Test
    void validatesDuplicateLicenseExpiredDateAndUploadedFileFormatAndSize() {
        // Duplicate license number owned by DR-2
        UpdateMyProfileRequest dupLicense = UpdateMyProfileRequest.builder()
                .phone("+91 9876543210")
                .licenseNumber("tn-99-existing")
                .licenseType("HMV")
                .licenseExpiry(LocalDate.now().plusYears(1))
                .licenseDocumentData(VALID_PNG_DATA_URL)
                .submitForVerification(true)
                .build();
        BusinessRuleException dupEx = assertThrows(BusinessRuleException.class,
                () -> driverService.updateMyProfile("DR-1", dupLicense));
        assertTrue(dupEx.getMessage().toLowerCase().contains("already registered"));

        // Expired driving license
        UpdateMyProfileRequest expired = UpdateMyProfileRequest.builder()
                .phone("+91 9876543210")
                .licenseNumber("TN-01-NEW-01")
                .licenseType("HMV")
                .licenseExpiry(LocalDate.now())
                .licenseDocumentData(VALID_PNG_DATA_URL)
                .submitForVerification(true)
                .build();
        assertThrows(BusinessRuleException.class, () -> driverService.updateMyProfile("DR-1", expired));

        // Invalid document format (spoofed text disguised with PNG prefix or unsupported txt)
        UpdateMyProfileRequest spoofed = UpdateMyProfileRequest.builder()
                .licenseDocumentData("data:image/png;base64," + Base64.getEncoder().encodeToString("NOT_A_PNG".getBytes()))
                .licenseDocumentType("image/png")
                .build();
        assertThrows(BusinessRuleException.class, () -> driverService.updateMyProfile("DR-1", spoofed));

        UpdateMyProfileRequest badMime = UpdateMyProfileRequest.builder()
                .licenseDocumentData("data:text/plain;base64," + Base64.getEncoder().encodeToString("hello".getBytes()))
                .licenseDocumentType("text/plain")
                .build();
        assertThrows(BusinessRuleException.class, () -> driverService.updateMyProfile("DR-1", badMime));

        // Document exceeding 5 MB decoded bytes (5 MB + 128 bytes)
        byte[] oversized = new byte[(5 * 1024 * 1024) + 128];
        oversized[0] = (byte) 0x89;
        oversized[1] = 0x50;
        oversized[2] = 0x4E;
        oversized[3] = 0x47;
        String oversizedDataUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(oversized);
        UpdateMyProfileRequest tooLarge = UpdateMyProfileRequest.builder()
                .licenseDocumentData(oversizedDataUrl)
                .licenseDocumentType("image/png")
                .build();
        BusinessRuleException sizeEx = assertThrows(BusinessRuleException.class,
                () -> driverService.updateMyProfile("DR-1", tooLarge));
        assertTrue(sizeEx.getMessage().contains("5 MB"));
        assertNull(driversById.get("DR-1").getLicenseDocumentData(), "Failed upload must not persist document");
    }

    @Test
    void provisionsMissingDriverRowOnceWithoutDuplicates() {
        User unprovisionedUser = User.builder()
                .id("USR-D3")
                .name("Driver Three")
                .email("driver3@fleetops.com")
                .phone("+91 9000011111")
                .role(Role.DRIVER)
                .active(true)
                .approvalStatus(UserApprovalStatus.APPROVED)
                .build();
        usersById.put(unprovisionedUser.getId(), unprovisionedUser);

        Driver provisioned = driverService.provisionMissingDriverProfile("driver3@fleetops.com");
        assertNotNull(provisioned);
        assertEquals("USR-D3", provisioned.getUserId());
        assertEquals(DriverVerificationStatus.PROFILE_INCOMPLETE, provisioned.getVerificationStatus());

        Driver secondCall = driverService.provisionMissingDriverProfile("driver3@fleetops.com");
        assertEquals(provisioned.getId(), secondCall.getId());
    }
}
