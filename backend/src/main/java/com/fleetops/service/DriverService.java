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

    private static final int MAX_BASE64_LENGTH = 7_500_000; // ~5.5MB decoded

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
    private RouteRepository routeRepository;

    @Autowired(required = false)
    private DeliveryRepository deliveryRepository;

    public List<Driver> getAll() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Driver> getAll(String search, DriverStatus status) {
        String query = search != null ? search.trim().toLowerCase() : "";
        return repository.findAll().stream()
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

        Driver driver = Driver.builder()
                .id("DR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .name(request.getName())
                .email(normalizedEmail)
                .phone(request.getPhone())
                .address(request.getAddress())
                .city(request.getCity())
                .licenseNumber(request.getLicenseNumber())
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
        if (request.getEmail() != null) driver.setEmail(request.getEmail().trim().toLowerCase());
        if (request.getPhone() != null) driver.setPhone(request.getPhone());
        if (request.getAddress() != null) driver.setAddress(request.getAddress());
        if (request.getCity() != null) driver.setCity(request.getCity());
        if (request.getLicenseNumber() != null) driver.setLicenseNumber(request.getLicenseNumber());
        if (request.getLicenseExpiry() != null) driver.setLicenseExpiry(request.getLicenseExpiry());
        if (request.getExperienceYears() != null) driver.setExperienceYears(request.getExperienceYears());
        if (request.getStatus() != null) driver.setStatus(request.getStatus());
        if (request.getVehicleId() != null) driver.setVehicleId(request.getVehicleId());
        if (request.getPerformanceRating() != null) driver.setPerformanceRating(request.getPerformanceRating());

        return repository.save(driver);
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
                }
            });
        }
    }

    public Driver updateStatus(String id, DriverStatus status) {
        if (status == null) {
            throw new BusinessRuleException("Driver status is required");
        }
        Driver driver = getById(id);
        driver.setStatus(status);
        return repository.save(driver);
    }

    public Driver assignVehicle(String driverId, String vehicleId) {
        Driver driver = getById(driverId);
        driver.setVehicleId(vehicleId);
        return repository.save(driver);
    }

    public List<Driver> getAvailable() {
        return repository.findAll().stream()
                .filter(d -> d.getStatus() == DriverStatus.AVAILABLE)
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
        return shipmentRepository.findAll().stream()
                .filter(s -> driverId != null && driverId.equalsIgnoreCase(s.getDriverId()))
                .collect(Collectors.toList());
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

    public Driver updateMyProfile(String driverId, UpdateMyProfileRequest request) {
        Driver driver = getById(driverId);

        if (request.getName() != null && !request.getName().isBlank()) {
            driver.setName(request.getName().trim());
            if (userRepository != null && driver.getUserId() != null) {
                userRepository.findById(driver.getUserId()).ifPresent(u -> {
                    u.setName(request.getName().trim());
                    userRepository.save(u);
                });
            }
        }
        if (request.getPhone() != null && !request.getPhone().isBlank()) {
            driver.setPhone(request.getPhone().trim());
            if (userRepository != null && driver.getUserId() != null) {
                userRepository.findById(driver.getUserId()).ifPresent(u -> {
                    u.setPhone(request.getPhone().trim());
                    userRepository.save(u);
                });
            }
        }
        if (request.getAddress() != null && !request.getAddress().isBlank()) {
            driver.setAddress(request.getAddress().trim());
        }
        if (request.getCity() != null && !request.getCity().isBlank()) {
            driver.setCity(request.getCity().trim());
        }
        if (request.getEmergencyContact() != null && !request.getEmergencyContact().isBlank()) {
            driver.setEmergencyContact(request.getEmergencyContact().trim());
        }
        if (request.getLicenseNumber() != null && !request.getLicenseNumber().isBlank()) {
            driver.setLicenseNumber(request.getLicenseNumber().trim().toUpperCase());
        }
        if (request.getLicenseType() != null && !request.getLicenseType().isBlank()) {
            driver.setLicenseType(request.getLicenseType().trim());
        }
        if (request.getLicenseExpiry() != null) {
            driver.setLicenseExpiry(request.getLicenseExpiry());
        }
        if (request.getExperienceYears() != null) {
            if (request.getExperienceYears() < 0 || request.getExperienceYears() > 60) {
                throw new BusinessRuleException("Experience years must be between 0 and 60");
            }
            driver.setExperienceYears(request.getExperienceYears());
        }
        if (request.getLicenseDocumentData() != null && !request.getLicenseDocumentData().isBlank()) {
            validateUploadedFile(request.getLicenseDocumentData(), request.getLicenseDocumentType(), true);
            driver.setLicenseDocumentData(request.getLicenseDocumentData());
            driver.setLicenseDocumentName(request.getLicenseDocumentName());
            driver.setLicenseDocumentType(request.getLicenseDocumentType());
        }
        if (request.getProfilePhotoData() != null && !request.getProfilePhotoData().isBlank()) {
            validateUploadedFile(request.getProfilePhotoData(), null, false);
            driver.setProfilePhotoData(request.getProfilePhotoData());
        }

        if (Boolean.TRUE.equals(request.getSubmitForVerification())) {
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
        return repository.save(driver);
    }

    public Driver verifyDriver(String driverId, VerifyDriverRequest request, String adminEmail) {
        Driver driver = getById(driverId);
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

        Driver saved = repository.save(driver);
        String recipient = saved.getUserId() != null && !saved.getUserId().isBlank() ? saved.getUserId() : saved.getEmail();

        if (notificationService != null) {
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
        return repository.findAll().stream()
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
            throw new BusinessRuleException("Uploaded file exceeds the 5 MB limit");
        }
        String lower = dataUrl.toLowerCase(Locale.ROOT);
        boolean isImage = lower.startsWith("data:image/png;base64,")
                || lower.startsWith("data:image/jpeg;base64,")
                || lower.startsWith("data:image/jpg;base64,")
                || lower.startsWith("data:image/webp;base64,");
        boolean isPdf = allowPdf && lower.startsWith("data:application/pdf;base64,");
        if (!isImage && !isPdf) {
            throw new BusinessRuleException(allowPdf
                    ? "Unsupported file format. Upload a PDF, PNG, JPG, or WEBP file."
                    : "Profile photo must be a PNG, JPG, or WEBP image.");
        }
    }

    private int verificationSortOrder(DriverVerificationStatus status) {
        if (status == DriverVerificationStatus.PENDING_VERIFICATION) return 0;
        if (status == DriverVerificationStatus.REJECTED) return 1;
        if (status == DriverVerificationStatus.PROFILE_INCOMPLETE) return 2;
        if (status == DriverVerificationStatus.VERIFIED) return 3;
        return 4;
    }
}
