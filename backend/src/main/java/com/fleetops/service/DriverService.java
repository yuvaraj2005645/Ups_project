package com.fleetops.service;

import com.fleetops.dto.CreateDriverRequest;
import com.fleetops.dto.DriverOperationsDtos;
import com.fleetops.dto.UpdateDriverRequest;
import com.fleetops.dto.UpdateMyProfileRequest;
import com.fleetops.dto.VerifyDriverRequest;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class DriverService {

    private static final int MAX_DOCUMENT_BYTES = 5 * 1024 * 1024;
    private static final int MAX_BASE64_LENGTH = 7_100_000; // fast fail before decoding (> 5 MB raw)

    private final DriverRepository repository;
    private final ShipmentRepository shipmentRepository;

    @Autowired(required = false)
    private UserRepository userRepository;

    @Autowired(required = false)
    private NotificationService notificationService;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    @Autowired(required = false)
    private CustomerRepository customerRepository;

    @Autowired(required = false)
    private com.fleetops.security.AuthLookupCache authLookupCache;

    @Autowired(required = false)
    private RouteRepository routeRepository;

    @Autowired(required = false)
    private DeliveryRepository deliveryRepository;

    @Autowired(required = false)
    private VehicleRepository vehicleRepository;

    @Autowired(required = false)
    private PerformanceQuerySupport performanceQuerySupport;

    public List<Driver> getAll() {
        return performanceQuerySupport != null
                ? performanceQuerySupport.findAllDriverSummaries(true)
                : repository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Driver> getAll(String search, DriverStatus status) {
        String query = search != null ? search.trim().toLowerCase() : "";
        List<Driver> source = performanceQuerySupport != null
                ? performanceQuerySupport.findAllDriverSummaries(true)
                : repository.findAll();
        return source.stream()
                .filter(d -> status == null || d.getStatus() == status)
                .filter(d -> query.isEmpty()
                        || (d.getName() != null && d.getName().toLowerCase().contains(query))
                        || (d.getEmail() != null && d.getEmail().toLowerCase().contains(query))
                        || (d.getCity() != null && d.getCity().toLowerCase().contains(query))
                        || (d.getLicenseNumber() != null && d.getLicenseNumber().toLowerCase().contains(query)))
                .collect(Collectors.toList());
    }

    public Driver getById(String id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Driver not found with ID: " + id));
    }

    public Driver create(CreateDriverRequest request) {
        String normalizedEmail = request.getEmail() != null ? request.getEmail().trim().toLowerCase() : "";
        if (!normalizedEmail.isEmpty() && repository.findByEmailIgnoreCase(normalizedEmail).isPresent()) {
            throw new BusinessRuleException("A driver with email " + normalizedEmail + " already exists.");
        }

        String linkedUserId = request.getUserId();
        if ((linkedUserId == null || linkedUserId.isBlank()) && userRepository != null && !normalizedEmail.isEmpty()) {
            linkedUserId = userRepository.findByEmailIgnoreCase(normalizedEmail)
                    .map(User::getId)
                    .orElse(null);
        }

        String normalizedLicense = normalizeUniqueLicenseNumber(request.getLicenseNumber(), null);

        Driver driver = Driver.builder()
                .id("DR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .name(request.getName())
                .email(normalizedEmail)
                .phone(request.getPhone())
                .address(request.getAddress())
                .city(request.getCity())
                .licenseNumber(normalizedLicense)
                .licenseExpiry(request.getLicenseExpiry())
                .experienceYears(request.getExperienceYears())
                .verificationStatus(DriverVerificationStatus.VERIFIED)
                .status(DriverStatus.AVAILABLE)
                .vehicleId(request.getVehicleId())
                .currentShipmentIds(new ArrayList<>())
                .createdAt(LocalDateTime.now())
                .userId(linkedUserId)
                .performanceRating(0.0)
                .totalDeliveries(0)
                .successfulDeliveries(0)
                .build();
        return repository.save(driver);
    }

    public Driver update(String id, UpdateDriverRequest request) {
        Driver driver = getById(id);

        if (request.getName() != null) driver.setName(request.getName());
        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            String normalizedEmail = request.getEmail().trim().toLowerCase();
            if (!normalizedEmail.equalsIgnoreCase(driver.getEmail())) {
                repository.findByEmailIgnoreCase(normalizedEmail).ifPresent(other -> {
                    if (!other.getId().equalsIgnoreCase(driver.getId())) {
                        throw new BusinessRuleException("Email " + normalizedEmail + " is already registered to another driver.");
                    }
                });
                if (userRepository != null) {
                    userRepository.findByEmailIgnoreCase(normalizedEmail).ifPresent(otherUser -> {
                        if (driver.getUserId() == null || !otherUser.getId().equalsIgnoreCase(driver.getUserId())) {
                            throw new BusinessRuleException("Email " + normalizedEmail + " is already in use by another account.");
                        }
                    });
                }
            }
            driver.setEmail(normalizedEmail);
        }
        if (request.getPhone() != null) driver.setPhone(request.getPhone());
        if (request.getAddress() != null) driver.setAddress(request.getAddress());
        if (request.getCity() != null) driver.setCity(request.getCity());
        if (request.getLicenseNumber() != null && !request.getLicenseNumber().isBlank()) {
            driver.setLicenseNumber(normalizeUniqueLicenseNumber(request.getLicenseNumber(), driver.getId()));
        }
        if (request.getLicenseExpiry() != null) driver.setLicenseExpiry(request.getLicenseExpiry());
        if (request.getExperienceYears() != null) driver.setExperienceYears(request.getExperienceYears());
        if (request.getStatus() != null) {
            if ((request.getStatus() == DriverStatus.AVAILABLE
                    || request.getStatus() == DriverStatus.ASSIGNED
                    || request.getStatus() == DriverStatus.ON_DELIVERY)
                    && driver.getVerificationStatus() != null
                    && driver.getVerificationStatus() != DriverVerificationStatus.VERIFIED) {
                throw new BusinessRuleException("Driver must be VERIFIED before setting status to " + request.getStatus());
            }
            driver.setStatus(request.getStatus());
        }
        if (request.getVehicleId() != null) driver.setVehicleId(request.getVehicleId());
        if (request.getPerformanceRating() != null) driver.setPerformanceRating(request.getPerformanceRating());

        Driver saved = repository.save(driver);
        if (userRepository != null && saved.getUserId() != null) {
            userRepository.findById(saved.getUserId()).ifPresent(u -> {
                boolean changed = false;
                if (request.getName() != null && !request.getName().isBlank()) {
                    u.setName(request.getName().trim());
                    changed = true;
                }
                if (request.getEmail() != null && !request.getEmail().isBlank()
                        && !saved.getEmail().equalsIgnoreCase(u.getEmail())) {
                    u.setEmail(saved.getEmail());
                    u.revokeTokens();
                    changed = true;
                }
                if (request.getPhone() != null && !request.getPhone().isBlank()) {
                    u.setPhone(request.getPhone().trim());
                    changed = true;
                }
                if (changed) {
                    userRepository.save(u);
                }
            });
        }
        return saved;
    }

    public void delete(String id) {
        Driver driver = getById(id);
        if (routeRepository != null) {
            boolean hasActiveRoute = routeRepository.findByDriverId(id).stream()
                    .anyMatch(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED);
            if (hasActiveRoute) {
                throw new BusinessRuleException("Cannot delete driver while assigned to an active or planned route. Reassign routes first.");
            }
        }
        String linkedUserId = driver.getUserId();
        boolean hasDeliveries = deliveryRepository != null && !deliveryRepository.findByDriverId(id).isEmpty();
        repository.deleteById(id);

        if (userRepository != null && linkedUserId != null && !linkedUserId.isBlank()) {
            userRepository.findById(linkedUserId).ifPresent(u -> {
                if (u.getRole() == Role.DRIVER) {
                    if (hasDeliveries) {
                        u.setActive(false);
                        userRepository.save(u);
                    } else {
                        userRepository.deleteById(u.getId());
                    }
                    if (authLookupCache != null) {
                        authLookupCache.evictUser(u.getId(), u.getEmail());
                    }
                }
            });
        }
    }

    public Driver updateStatus(String id, DriverStatus status) {
        if (status == null) {
            throw new BusinessRuleException("Driver status is required");
        }
        Driver driver = getById(id);
        if ((status == DriverStatus.AVAILABLE
                || status == DriverStatus.ASSIGNED
                || status == DriverStatus.ON_DELIVERY)
                && driver.getVerificationStatus() != null
                && driver.getVerificationStatus() != DriverVerificationStatus.VERIFIED) {
            throw new BusinessRuleException("Driver must be VERIFIED before setting status to " + status);
        }
        driver.setStatus(status);
        return repository.save(driver);
    }

    public Driver assignVehicle(String driverId, String vehicleId) {
        Driver driver = getById(driverId);
        String previousVehicleId = driver.getVehicleId();
        driver.setVehicleId(vehicleId);
        Driver saved = repository.save(driver);

        if (vehicleRepository != null) {
            if (previousVehicleId != null && !previousVehicleId.isBlank()
                    && !previousVehicleId.equalsIgnoreCase(vehicleId)) {
                vehicleRepository.findById(previousVehicleId).ifPresent(oldV -> {
                    if (driverId.equalsIgnoreCase(oldV.getDriverId())) {
                        oldV.setDriverId(null);
                        vehicleRepository.save(oldV);
                    }
                });
            }
            if (vehicleId != null && !vehicleId.isBlank()) {
                vehicleRepository.findById(vehicleId).ifPresent(newV -> {
                    newV.setDriverId(saved.getId());
                    if (newV.getStatus() == VehicleStatus.AVAILABLE) {
                        newV.setStatus(VehicleStatus.ASSIGNED);
                    }
                    vehicleRepository.save(newV);
                });
            }
        }
        return saved;
    }

    public List<Driver> getAvailable() {
        return repository.findByStatus(DriverStatus.AVAILABLE).stream()
                .filter(d -> d.getVerificationStatus() == null
                        || d.getVerificationStatus() == DriverVerificationStatus.VERIFIED)
                .collect(Collectors.toList());
    }

    public Driver assign(String driverId, String shipmentId) {
        Driver driver = getById(driverId);
        if (driver.getCurrentShipmentIds() == null) {
            driver.setCurrentShipmentIds(new ArrayList<>());
        }
        if (shipmentId != null && !driver.getCurrentShipmentIds().contains(shipmentId)) {
            driver.getCurrentShipmentIds().add(shipmentId);
        }
        if (driver.getStatus() == DriverStatus.AVAILABLE) {
            driver.setStatus(DriverStatus.ASSIGNED);
        }
        return repository.save(driver);
    }

    public Driver release(String driverId, String shipmentId) {
        Driver driver = repository.findById(driverId).orElse(null);
        if (driver != null) {
            if (driver.getCurrentShipmentIds() != null) {
                driver.getCurrentShipmentIds().remove(shipmentId);
                if (driver.getCurrentShipmentIds().isEmpty()
                        && driver.getStatus() != DriverStatus.ON_LEAVE
                        && driver.getStatus() != DriverStatus.INACTIVE) {
                    driver.setStatus(DriverStatus.AVAILABLE);
                }
            }
            repository.save(driver);
        }
        return driver;
    }

    public List<Shipment> getDriverShipments(String driverId) {
        if (driverId == null || driverId.isBlank()) return List.of();
        return shipmentRepository.findByDriverId(driverId);
    }

    public Driver findByUserId(String userId) {
        if (userId == null || userId.isBlank()) return null;
        return repository.findByUserId(userId).orElse(null);
    }

    public Driver findByEmail(String email) {
        if (email == null || email.isBlank()) return null;
        if (userRepository != null) {
            Optional<User> userOpt = userRepository.findByEmailIgnoreCase(email.trim());
            if (userOpt.isPresent()) {
                User user = userOpt.get();
                Optional<Driver> byUserId = repository.findByUserId(user.getId());
                if (byUserId.isPresent()) {
                    return byUserId.get();
                }
                Optional<Driver> byEmail = repository.findByEmailIgnoreCase(user.getEmail());
                if (byEmail.isPresent()) {
                    Driver d = byEmail.get();
                    if (d.getUserId() == null || d.getUserId().isBlank()) {
                        d.setUserId(user.getId());
                        return repository.save(d);
                    }
                    return d;
                }
            }
        }
        return repository.findByEmailIgnoreCase(email.trim()).orElse(null);
    }

    public Driver provisionMissingDriverProfile(String email) {
        if (email == null || email.isBlank() || userRepository == null) {
            return null;
        }
        User user = userRepository.findByEmailIgnoreCase(email.trim()).orElse(null);
        if (user == null || user.getRole() != Role.DRIVER) {
            return null;
        }
        Driver existing = repository.findByUserId(user.getId())
                .or(() -> repository.findByEmailIgnoreCase(user.getEmail()))
                .orElse(null);
        if (existing != null) {
            if (existing.getUserId() == null || existing.getUserId().isBlank()) {
                existing.setUserId(user.getId());
                return repository.save(existing);
            }
            return existing;
        }
        return repository.save(Driver.builder()
                .id("DR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .name(user.getName())
                .email(user.getEmail().toLowerCase(Locale.ROOT))
                .phone(user.getPhone())
                .verificationStatus(DriverVerificationStatus.PROFILE_INCOMPLETE)
                .status(DriverStatus.INACTIVE)
                .userId(user.getId())
                .createdAt(LocalDateTime.now())
                .performanceRating(0.0)
                .totalDeliveries(0)
                .successfulDeliveries(0)
                .build());
    }

    private String normalizeUniqueLicenseNumber(String rawLicense, String currentDriverId) {
        if (rawLicense == null || rawLicense.isBlank()) {
            return null;
        }
        String normalized = rawLicense.trim().toUpperCase(Locale.ROOT);
        repository.findByLicenseNumberIgnoreCase(normalized).ifPresent(existing -> {
            if (currentDriverId == null || !existing.getId().equalsIgnoreCase(currentDriverId)) {
                throw new BusinessRuleException("Driving license number " + normalized + " is already registered to another driver.");
            }
        });
        return normalized;
    }

    public Driver updateMyProfile(String driverId, UpdateMyProfileRequest request) {
        Driver driver = getById(driverId);

        boolean profileDetailsChanged = false;
        if (request.getName() != null && !request.getName().isBlank()) {
            String trimmedName = request.getName().trim();
            if (!trimmedName.equals(driver.getName())) {
                driver.setName(trimmedName);
                profileDetailsChanged = true;
            }
            if (userRepository != null && driver.getUserId() != null) {
                userRepository.findById(driver.getUserId()).ifPresent(u -> {
                    u.setName(trimmedName);
                    userRepository.save(u);
                });
            }
        }
        if (request.getPhone() != null && !request.getPhone().isBlank()) {
            String trimmedPhone = request.getPhone().trim();
            if (!trimmedPhone.equals(driver.getPhone())) {
                driver.setPhone(trimmedPhone);
                profileDetailsChanged = true;
            }
            if (userRepository != null && driver.getUserId() != null) {
                userRepository.findById(driver.getUserId()).ifPresent(u -> {
                    u.setPhone(trimmedPhone);
                    userRepository.save(u);
                });
            }
        }
        if (request.getAddress() != null && !request.getAddress().isBlank()) {
            String trimmedAddr = request.getAddress().trim();
            if (!trimmedAddr.equals(driver.getAddress())) {
                driver.setAddress(trimmedAddr);
                profileDetailsChanged = true;
            }
        }
        if (request.getCity() != null && !request.getCity().isBlank()) {
            String trimmedCity = request.getCity().trim();
            if (!trimmedCity.equals(driver.getCity())) {
                driver.setCity(trimmedCity);
                profileDetailsChanged = true;
            }
        }
        if (request.getEmergencyContact() != null && !request.getEmergencyContact().isBlank()) {
            String trimmedEmergency = request.getEmergencyContact().trim();
            if (!trimmedEmergency.equals(driver.getEmergencyContact())) {
                driver.setEmergencyContact(trimmedEmergency);
                profileDetailsChanged = true;
            }
        }
        boolean credentialsChanged = false;
        if (request.getLicenseNumber() != null && !request.getLicenseNumber().isBlank()) {
            String nextNum = normalizeUniqueLicenseNumber(request.getLicenseNumber(), driver.getId());
            if (!nextNum.equals(driver.getLicenseNumber())) {
                driver.setLicenseNumber(nextNum);
                credentialsChanged = true;
            }
        }
        if (request.getLicenseType() != null && !request.getLicenseType().isBlank()) {
            String nextType = request.getLicenseType().trim();
            if (!nextType.equals(driver.getLicenseType())) {
                driver.setLicenseType(nextType);
                credentialsChanged = true;
            }
        }
        if (request.getLicenseExpiry() != null) {
            if (!request.getLicenseExpiry().isAfter(LocalDate.now())) {
                throw new BusinessRuleException("Driving license expiry date must be in the future");
            }
            if (!request.getLicenseExpiry().equals(driver.getLicenseExpiry())) {
                driver.setLicenseExpiry(request.getLicenseExpiry());
                credentialsChanged = true;
            }
        }
        if (request.getExperienceYears() != null) {
            if (request.getExperienceYears() < 0 || request.getExperienceYears() > 60) {
                throw new BusinessRuleException("Experience years must be between 0 and 60");
            }
            if (driver.getExperienceYears() != request.getExperienceYears()) {
                driver.setExperienceYears(request.getExperienceYears());
                profileDetailsChanged = true;
            }
        }
        if (request.getLicenseDocumentData() != null && !request.getLicenseDocumentData().isBlank()) {
            validateUploadedFile(request.getLicenseDocumentData(), request.getLicenseDocumentType(), true);
            if (!request.getLicenseDocumentData().equals(driver.getLicenseDocumentData())) {
                driver.setLicenseDocumentData(request.getLicenseDocumentData());
                driver.setLicenseDocumentName(request.getLicenseDocumentName());
                driver.setLicenseDocumentType(request.getLicenseDocumentType());
                credentialsChanged = true;
            }
        }
        if (request.getProfilePhotoData() != null && !request.getProfilePhotoData().isBlank()) {
            validateUploadedFile(request.getProfilePhotoData(), null, false);
            if (!request.getProfilePhotoData().equals(driver.getProfilePhotoData())) {
                driver.setProfilePhotoData(request.getProfilePhotoData());
                profileDetailsChanged = true;
            }
        }

        if (Boolean.TRUE.equals(request.getSubmitForVerification())
                && driver.getVerificationStatus() == DriverVerificationStatus.PENDING_VERIFICATION
                && !credentialsChanged
                && !profileDetailsChanged) {
            throw new BusinessRuleException("Your profile is already submitted and pending administrator verification.");
        }

        if (driver.getVerificationStatus() == DriverVerificationStatus.VERIFIED
                && Boolean.TRUE.equals(request.getSubmitForVerification())
                && !credentialsChanged) {
            throw new BusinessRuleException("Your driving licence is already verified.");
        }

        if (credentialsChanged
                && driver.getVerificationStatus() == DriverVerificationStatus.VERIFIED
                && (driver.getStatus() == DriverStatus.ASSIGNED || driver.getStatus() == DriverStatus.ON_DELIVERY)) {
            throw new BusinessRuleException("Cannot modify driving licence credentials while assigned to an active route or delivery.");
        }

        // Prevent a VERIFIED driver from altering license credentials without triggering re-verification
        boolean submitCredentials = Boolean.TRUE.equals(request.getSubmitForVerification())
                || (credentialsChanged && driver.getVerificationStatus() == DriverVerificationStatus.VERIFIED);

        if (submitCredentials) {
            validateProfileForVerification(driver);
            driver.setVerificationStatus(DriverVerificationStatus.PENDING_VERIFICATION);
            driver.setRejectionReason(null);
            driver.setVerifiedBy(null);
            driver.setVerifiedAt(null);
            Driver saved = repository.save(driver);

            if (notificationService != null) {
                notificationService.addNotification(
                        NotificationType.DRIVER_VERIFICATION,
                        "Driver Verification Request",
                        "Driver " + saved.getName() + " (" + saved.getId() + ") submitted license credentials for admin approval.",
                        saved.getId(),
                        null
                );
            }
            if (auditLogService != null) {
                auditLogService.recordCurrent("DRIVER_CREDENTIALS_SUBMITTED", "DRIVER", saved.getId(),
                        "License " + saved.getLicenseNumber() + " submitted for verification");
            }
            return saved;
        }

        if (request.getStatus() != null) {
            if (driver.getVerificationStatus() != null
                    && driver.getVerificationStatus() != DriverVerificationStatus.VERIFIED) {
                throw new BusinessRuleException("Your account must be verified by an Administrator before going on duty");
            }
            if (request.getStatus() != DriverStatus.AVAILABLE && request.getStatus() != DriverStatus.ON_LEAVE) {
                throw new BusinessRuleException("Drivers may only toggle shift status between AVAILABLE and ON_LEAVE");
            }
            if (driver.getStatus() == DriverStatus.ASSIGNED || driver.getStatus() == DriverStatus.ON_DELIVERY) {
                throw new BusinessRuleException("Cannot go off duty while actively assigned to a route or delivery");
            }
            driver.setStatus(request.getStatus());
        }
        Driver savedProfile = repository.save(driver);
        if (auditLogService != null) {
            auditLogService.recordCurrent(
                    request.getStatus() != null ? "DRIVER_AVAILABILITY_UPDATED" : "DRIVER_PROFILE_UPDATED",
                    "DRIVER",
                    savedProfile.getId(),
                    request.getStatus() != null
                            ? "Driver availability changed to " + savedProfile.getStatus()
                            : "Driver personal profile details updated"
            );
        }
        return savedProfile;
    }

    public Driver verifyDriver(String driverId, VerifyDriverRequest request, String adminEmail) {
        Driver driver = getById(driverId);
        DriverVerificationStatus currentStatus = driver.getVerificationStatus();
        if (currentStatus == DriverVerificationStatus.VERIFIED) {
            throw new BusinessRuleException("This driver is already verified and cannot be approved again.");
        }
        if (currentStatus == DriverVerificationStatus.REJECTED) {
            throw new BusinessRuleException("This driver's verification was rejected. Wait for the driver to resubmit corrected details before reviewing again.");
        }
        if (currentStatus != DriverVerificationStatus.PENDING_VERIFICATION) {
            throw new BusinessRuleException("Driver verification can only be reviewed when status is PENDING_VERIFICATION.");
        }

        DriverVerificationStatus targetStatus = request.getStatus();
        if (targetStatus != DriverVerificationStatus.VERIFIED && targetStatus != DriverVerificationStatus.REJECTED) {
            throw new BusinessRuleException("Verification decision must be VERIFIED or REJECTED");
        }
        if (targetStatus == DriverVerificationStatus.REJECTED
                && (request.getRejectionReason() == null || request.getRejectionReason().isBlank())) {
            throw new BusinessRuleException("A rejection reason is required when rejecting a driver");
        }

        String reviewer = adminEmail;
        if (userRepository != null && adminEmail != null) {
            reviewer = userRepository.findByEmailIgnoreCase(adminEmail)
                    .map(u -> u.getName() + " (" + u.getEmail() + ")")
                    .orElse(adminEmail);
        }
        if (reviewer != null && reviewer.length() > 100) {
            reviewer = reviewer.substring(0, 100);
        }

        driver.setVerificationStatus(targetStatus);
        driver.setVerifiedBy(reviewer);
        driver.setVerifiedAt(LocalDateTime.now());
        if (targetStatus == DriverVerificationStatus.VERIFIED) {
            driver.setRejectionReason(null);
            if (driver.getStatus() == DriverStatus.INACTIVE || driver.getStatus() == null) {
                driver.setStatus(DriverStatus.AVAILABLE);
            }
        } else {
            driver.setRejectionReason(request.getRejectionReason().trim());
        }

        if ((driver.getUserId() == null || driver.getUserId().isBlank())
                && userRepository != null && driver.getEmail() != null) {
            userRepository.findByEmailIgnoreCase(driver.getEmail().trim())
                    .ifPresent(u -> driver.setUserId(u.getId()));
        }

        Driver saved = repository.save(driver);
        String recipient = saved.getUserId() != null && !saved.getUserId().isBlank() ? saved.getUserId() : null;

        if (notificationService != null && recipient != null) {
            if (targetStatus == DriverVerificationStatus.VERIFIED) {
                notificationService.addNotification(
                        NotificationType.DRIVER_ACCOUNT_STATUS,
                        "Account Verified",
                        "Your driver credentials have been approved. You are now eligible for route and delivery assignments.",
                        saved.getId(),
                        recipient
                );
            } else {
                notificationService.addNotification(
                        NotificationType.DRIVER_ACCOUNT_STATUS,
                        "Verification Rejected",
                        "Your driver verification was rejected: " + saved.getRejectionReason() + ". Please update your profile and resubmit.",
                        saved.getId(),
                        recipient
                );
            }
        }
        if (auditLogService != null) {
            auditLogService.recordCurrent("DRIVER_" + targetStatus.name(), "DRIVER", saved.getId(),
                    "Driver verification set to " + targetStatus + " by " + reviewer);
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Driver> getSubmissions(DriverVerificationStatus status) {
        List<Driver> source = performanceQuerySupport != null
                ? performanceQuerySupport.findAllDriverSummaries(false)
                : repository.findAll();
        return source.stream()
                .filter(d -> status == null || d.getVerificationStatus() == status)
                .sorted(Comparator.comparingInt((Driver d) -> verificationSortOrder(d.getVerificationStatus()))
                        .thenComparing(Driver::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<DriverOperationsDtos.DriverShipmentItem> getEnrichedDriverShipments(String driverId) {
        if (driverId == null || driverId.isBlank()) return List.of();

        Map<String, Route> routesById = new HashMap<>();
        Set<String> routeAssignedShipmentIds = new LinkedHashSet<>();
        Map<String, Route> shipmentToRouteMap = new HashMap<>();

        if (routeRepository != null) {
            routeRepository.findByDriverId(driverId).forEach(r -> {
                routesById.put(r.getId(), r);
                if (r.getShipmentIds() != null) {
                    for (String sid : r.getShipmentIds()) {
                        routeAssignedShipmentIds.add(sid);
                        shipmentToRouteMap.putIfAbsent(sid, r);
                    }
                }
            });
        }

        Map<String, Delivery> deliveryByShipmentId = new HashMap<>();
        if (deliveryRepository != null) {
            deliveryRepository.findByDriverId(driverId).forEach(d -> {
                if (d.getShipmentId() != null) {
                    deliveryByShipmentId.putIfAbsent(d.getShipmentId(), d);
                }
            });
        }

        Map<String, Shipment> combined = new LinkedHashMap<>();
        shipmentRepository.findByDriverId(driverId).forEach(s -> combined.put(s.getId(), s));
        if (!routeAssignedShipmentIds.isEmpty()) {
            List<String> missingIds = routeAssignedShipmentIds.stream()
                    .filter(id -> !combined.containsKey(id))
                    .toList();
            if (!missingIds.isEmpty()) {
                shipmentRepository.findAllById(missingIds).forEach(s -> combined.put(s.getId(), s));
            }
        }

        List<Shipment> matchedShipments = combined.values().stream()
                .sorted(Comparator.comparing(Shipment::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        Map<String, Customer> customersById = new HashMap<>();
        if (customerRepository != null && !matchedShipments.isEmpty()) {
            Set<String> customerIds = matchedShipments.stream()
                    .map(Shipment::getCustomerId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            if (!customerIds.isEmpty()) {
                customerRepository.findAllById(customerIds).forEach(c -> customersById.put(c.getId(), c));
            }
        }

        return matchedShipments.stream()
                .map(s -> {
                    Customer customer = s.getCustomerId() != null ? customersById.get(s.getCustomerId()) : null;
                    Route linkedRoute = s.getRouteId() != null ? routesById.get(s.getRouteId()) : shipmentToRouteMap.get(s.getId());
                    if (linkedRoute == null && s.getRouteId() != null && routeRepository != null) {
                        linkedRoute = routeRepository.findById(s.getRouteId()).orElse(null);
                    }
                    Delivery linkedDelivery = deliveryByShipmentId.get(s.getId());
                    return DriverOperationsDtos.DriverShipmentItem.builder()
                            .id(s.getId())
                            .customerId(s.getCustomerId())
                            .customerName(s.getCustomerName() != null ? s.getCustomerName() : (customer != null ? customer.getName() : null))
                            .customerPhone(customer != null ? customer.getPhone() : null)
                            .pickupAddress(s.getPickupAddress())
                            .deliveryAddress(s.getDeliveryAddress())
                            .packageDescription(s.getPackageDescription())
                            .weightKg(s.getWeightKg())
                            .volumeM3(s.getVolumeM3())
                            .quantity(s.getQuantity())
                            .priority(s.getPriority() != null ? s.getPriority().name() : null)
                            .status(s.getStatus() != null ? s.getStatus().name() : null)
                            .expectedDeliveryDate(s.getExpectedDeliveryDate() != null ? s.getExpectedDeliveryDate().toString() : null)
                            .routeId(s.getRouteId() != null ? s.getRouteId() : (linkedRoute != null ? linkedRoute.getId() : null))
                            .routeName(linkedRoute != null ? linkedRoute.getName() : null)
                            .vehicleId(s.getVehicleId() != null ? s.getVehicleId() : (linkedRoute != null ? linkedRoute.getVehicleId() : null))
                            .deliveryId(linkedDelivery != null ? linkedDelivery.getId() : null)
                            .deliveryStatus(linkedDelivery != null && linkedDelivery.getStatus() != null ? linkedDelivery.getStatus().name() : null)
                            .notes(s.getNotes())
                            .createdAt(s.getCreatedAt() != null ? s.getCreatedAt().toString() : null)
                            .updatedAt(s.getUpdatedAt() != null ? s.getUpdatedAt().toString() : null)
                            .build();
                })
                .collect(Collectors.toList());
    }

    private void validateProfileForVerification(Driver driver) {
        if (driver.getPhone() == null || driver.getPhone().isBlank()) {
            throw new BusinessRuleException("Mobile phone number is required");
        }
        if (driver.getLicenseNumber() == null || driver.getLicenseNumber().isBlank()) {
            throw new BusinessRuleException("Driving license number is required");
        }
        if (driver.getLicenseType() == null || driver.getLicenseType().isBlank()) {
            throw new BusinessRuleException("License class/type is required");
        }
        if (driver.getLicenseExpiry() == null) {
            throw new BusinessRuleException("License expiry date is required");
        }
        if (!driver.getLicenseExpiry().isAfter(LocalDate.now())) {
            throw new BusinessRuleException("Driving license must not be expired");
        }
        if (driver.getLicenseDocumentData() == null || driver.getLicenseDocumentData().isBlank()) {
            throw new BusinessRuleException("Driving license document upload is required");
        }
    }

    private void validateUploadedFile(String dataUrl, String declaredMimeType, boolean allowPdf) {
        if (dataUrl.length() > MAX_BASE64_LENGTH) {
            throw new BusinessRuleException("Uploaded document exceeds the 5 MB limit");
        }
        int commaIdx = dataUrl.indexOf(',');
        if (!dataUrl.startsWith("data:") || commaIdx < 0) {
            throw new BusinessRuleException(allowPdf
                    ? "Unsupported file format. Upload a PDF, PNG, JPG, JPEG, or WEBP file."
                    : "Profile photo must be a PNG, JPG, JPEG, or WEBP image.");
        }
        String header = dataUrl.substring(5, commaIdx).toLowerCase(Locale.ROOT);
        if (!header.endsWith(";base64")) {
            throw new BusinessRuleException("Uploaded file must be Base64 encoded.");
        }
        String embeddedMime = header.substring(0, header.length() - ";base64".length()).trim();
        Set<String> allowed = allowPdf
                ? Set.of("application/pdf", "image/png", "image/jpeg", "image/jpg", "image/webp")
                : Set.of("image/png", "image/jpeg", "image/jpg", "image/webp");
        if (!allowed.contains(embeddedMime)) {
            throw new BusinessRuleException(allowPdf
                    ? "Unsupported file format. Upload a PDF, PNG, JPG, JPEG, or WEBP file."
                    : "Profile photo must be a PNG, JPG, JPEG, or WEBP image.");
        }
        if (declaredMimeType != null && !declaredMimeType.isBlank()) {
            String cleanDeclared = declaredMimeType.trim().toLowerCase(Locale.ROOT);
            if (!allowed.contains(cleanDeclared)) {
                throw new BusinessRuleException(allowPdf
                        ? "Unsupported file format. Upload a PDF, PNG, JPG, JPEG, or WEBP file."
                        : "Profile photo must be a PNG, JPG, JPEG, or WEBP image.");
            }
            String normEmbedded = "image/jpg".equals(embeddedMime) ? "image/jpeg" : embeddedMime;
            String normDeclared = "image/jpg".equals(cleanDeclared) ? "image/jpeg" : cleanDeclared;
            if (!normDeclared.equals(normEmbedded)) {
                throw new BusinessRuleException("Declared document MIME type does not match uploaded file content.");
            }
        }
        String base64Payload = dataUrl.substring(commaIdx + 1).replaceAll("\\s+", "");
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(base64Payload);
        } catch (IllegalArgumentException ex) {
            throw new BusinessRuleException("Uploaded file content is invalid or corrupted.");
        }
        if (decoded.length == 0) {
            throw new BusinessRuleException("Uploaded file cannot be empty.");
        }
        if (decoded.length > MAX_DOCUMENT_BYTES) {
            throw new BusinessRuleException("Uploaded document exceeds the 5 MB limit");
        }
        if (!matchesExpectedMagicBytes(embeddedMime, decoded)) {
            throw new BusinessRuleException("Uploaded file contents do not match the declared document format.");
        }
    }

    private boolean matchesExpectedMagicBytes(String mime, byte[] bytes) {
        if ("application/pdf".equals(mime)) {
            return bytes.length >= 5
                    && bytes[0] == 0x25 && bytes[1] == 0x50 && bytes[2] == 0x44 && bytes[3] == 0x46 && bytes[4] == 0x2D;
        }
        if ("image/png".equals(mime)) {
            return bytes.length >= 8
                    && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47;
        }
        if ("image/jpeg".equals(mime) || "image/jpg".equals(mime)) {
            return bytes.length >= 3
                    && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
        }
        if ("image/webp".equals(mime)) {
            return bytes.length >= 12
                    && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
        }
        return false;
    }

    private int verificationSortOrder(DriverVerificationStatus status) {
        if (status == DriverVerificationStatus.PENDING_VERIFICATION) return 0;
        if (status == DriverVerificationStatus.REJECTED) return 1;
        if (status == DriverVerificationStatus.PROFILE_INCOMPLETE) return 2;
        if (status == DriverVerificationStatus.VERIFIED) return 3;
        return 4;
    }
}
