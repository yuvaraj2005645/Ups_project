package com.fleetops.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleetops.ai.AiClient;
import com.fleetops.ai.AiMetadata;
import com.fleetops.dto.ai.*;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.*;
import com.fleetops.repository.DeliveryRepository;
import com.fleetops.repository.DriverRepository;
import com.fleetops.repository.RouteRepository;
import com.fleetops.repository.ShipmentRepository;
import com.fleetops.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class DriverAiService {

    private final DriverRepository driverRepository;
    private final ShipmentRepository shipmentRepository;
    private final RouteRepository routeRepository;
    private final VehicleRepository vehicleRepository;
    private final DeliveryRepository deliveryRepository;
    private final ShipmentService shipmentService;
    private final NotificationService notificationService;
    private final DriverService driverService;
    private final AiClient aiClient;
    private final ObjectMapper objectMapper;

    private static final Pattern SHIPMENT_PATTERN = Pattern.compile("\\bSH-[0-9A-Z-]+\\b", Pattern.CASE_INSENSITIVE);

    public Driver getDriverForUser(String userEmail, String requestedDriverId) {
        if (userEmail != null && !userEmail.isBlank()) {
            Driver ownDriver = driverService.findByEmail(userEmail);
            if (ownDriver != null) {
                if (requestedDriverId != null && !requestedDriverId.isBlank()
                        && !ownDriver.getId().equalsIgnoreCase(requestedDriverId)) {
                    throw new AccessDeniedException("Drivers can only access their own operational data");
                }
                return ownDriver;
            }
        }
        if (requestedDriverId != null && !requestedDriverId.isBlank()) {
            Driver d = driverRepository.findById(requestedDriverId).orElse(null);
            if (d != null) return d;
        }
        throw new ResourceNotFoundException("Driver profile not found for this account");
    }

    public void assertDriverOwnsShipment(Driver driver, Shipment shipment) {
        if (driver != null && shipment.getDriverId() != null && !shipment.getDriverId().equalsIgnoreCase(driver.getId())) {
            throw new AccessDeniedException("Driver " + driver.getName() + " is not assigned to shipment " + shipment.getId());
        }
    }

    // ========================================================
    // A. Driver Day Planner
    // ========================================================
    @Transactional(readOnly = true)
    public DriverDayPlanResponse getDayPlan(String userEmail, String driverId) {
        Driver driver = getDriverForUser(userEmail, driverId);

        // Fetch shipments assigned to this driver
        List<Shipment> driverShipments = shipmentRepository.findAll().stream()
                .filter(s -> driver.getId().equalsIgnoreCase(s.getDriverId()))
                .filter(s -> s.getStatus() != ShipmentStatus.CANCELLED && s.getStatus() != ShipmentStatus.RETURNED)
                .collect(Collectors.toList());

        // Fetch route assigned to this driver
        List<Route> routes = routeRepository.findAll().stream()
                .filter(r -> driver.getId().equalsIgnoreCase(r.getDriverId()))
                .sorted(Comparator.comparing(Route::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());

        Route activeRoute = routes.stream()
                .filter(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED)
                .findFirst()
                .orElse(routes.isEmpty() ? null : routes.get(0));

        Vehicle vehicle = driver.getVehicleId() != null
                ? vehicleRepository.findById(driver.getVehicleId()).orElse(null)
                : null;

        List<DriverDayPlanResponse.DayPlanItem> planItems = new ArrayList<>();
        Map<String, RouteStop> stopsByShipment = new HashMap<>();

        if (activeRoute != null && activeRoute.getStops() != null) {
            for (RouteStop stop : activeRoute.getStops()) {
                if (stop.getShipmentId() != null) {
                    stopsByShipment.put(stop.getShipmentId(), stop);
                }
            }
        }

        int seq = 1;
        if (activeRoute != null && activeRoute.getStops() != null && !activeRoute.getStops().isEmpty()) {
            for (RouteStop stop : activeRoute.getStops()) {
                Shipment matchedShipment = driverShipments.stream()
                        .filter(s -> s.getId().equalsIgnoreCase(stop.getShipmentId()))
                        .findFirst()
                        .orElse(null);

                String shipmentId = stop.getShipmentId() != null ? stop.getShipmentId() : "N/A";
                String customer = matchedShipment != null ? matchedShipment.getCustomerName() : "Scheduled Stop Customer";
                String address = stop.getAddress() != null ? stop.getAddress() : (matchedShipment != null ? matchedShipment.getDeliveryAddress() : "Destination Address");
                String city = stop.getCity() != null ? stop.getCity() : "";
                String timeWindow = stop.getEstimatedArrival() != null && !stop.getEstimatedArrival().isBlank()
                        ? stop.getEstimatedArrival()
                        : "Slot pending dispatch";
                String status = matchedShipment != null ? matchedShipment.getStatus().name() : (stop.getStatus() != null ? stop.getStatus().name() : "PENDING");
                double weight = matchedShipment != null ? matchedShipment.getWeightKg() : 0.0;
                double volume = matchedShipment != null ? matchedShipment.getVolumeM3() : 0.0;
                String priority = matchedShipment != null && matchedShipment.getPriority() != null ? matchedShipment.getPriority().name() : "STANDARD";

                List<String> proofRequirements = new ArrayList<>();
                proofRequirements.add("Receiver Signature");
                proofRequirements.add("Receiver Full Name");
                if (weight > 50 || "HIGH".equalsIgnoreCase(priority) || "URGENT".equalsIgnoreCase(priority)) {
                    proofRequirements.add("Proof Photo");
                }

                planItems.add(DriverDayPlanResponse.DayPlanItem.builder()
                        .sequence(stop.getSequence() > 0 ? stop.getSequence() : seq++)
                        .shipmentId(shipmentId)
                        .customerName(customer)
                        .destinationAddress(address)
                        .city(city)
                        .expectedTimeWindow(timeWindow)
                        .currentStatus(status)
                        .weightKg(weight)
                        .volumeM3(volume)
                        .priority(priority)
                        .requiredProofItems(proofRequirements)
                        .stopStatus(stop.getStatus() != null ? stop.getStatus().name() : "PENDING")
                        .notes(stop.getNotes())
                        .build());
            }
        } else {
            // No route stops configured: fall back safely to assigned shipments
            for (Shipment s : driverShipments) {
                List<String> proofRequirements = new ArrayList<>();
                proofRequirements.add("Receiver Signature");
                proofRequirements.add("Receiver Full Name");
                if (s.getWeightKg() > 50 || s.getPriority() == ShipmentPriority.HIGH || s.getPriority() == ShipmentPriority.URGENT) {
                    proofRequirements.add("Proof Photo");
                }

                planItems.add(DriverDayPlanResponse.DayPlanItem.builder()
                        .sequence(seq++)
                        .shipmentId(s.getId())
                        .customerName(s.getCustomerName())
                        .destinationAddress(s.getDeliveryAddress())
                        .city("")
                        .expectedTimeWindow(s.getExpectedDeliveryDate() != null ? s.getExpectedDeliveryDate().toString() : "Delivery date pending")
                        .currentStatus(s.getStatus().name())
                        .weightKg(s.getWeightKg())
                        .volumeM3(s.getVolumeM3())
                        .priority(s.getPriority() != null ? s.getPriority().name() : "STANDARD")
                        .requiredProofItems(proofRequirements)
                        .stopStatus(s.getStatus() == ShipmentStatus.DELIVERED ? "COMPLETED" : "PENDING")
                        .notes(s.getNotes())
                        .build());
            }
        }

        int completed = (int) planItems.stream()
                .filter(i -> "DELIVERED".equalsIgnoreCase(i.getCurrentStatus()) || "COMPLETED".equalsIgnoreCase(i.getStopStatus()))
                .count();
        int pending = planItems.size() - completed;

        String scheduleNotice = activeRoute == null
                ? "Route sequence and arrival time windows have not yet been assigned by dispatch. Listing current manifest shipments."
                : (activeRoute.getStops() == null || activeRoute.getStops().isEmpty()
                ? "No sequenced route stops were defined for active corridor. Presenting unsequenced manifest."
                : null);

        return DriverDayPlanResponse.builder()
                .driverId(driver.getId())
                .driverName(driver.getName())
                .shiftDate(LocalDate.now())
                .assignedVehicleId(vehicle != null ? vehicle.getId() : (driver.getVehicleId() != null ? driver.getVehicleId() : "Unassigned"))
                .vehicleRegistration(vehicle != null ? vehicle.getRegistrationNumber() : "N/A")
                .assignedRouteId(activeRoute != null ? activeRoute.getId() : "Unassigned")
                .routeName(activeRoute != null ? activeRoute.getName() : "Direct Manifest Drops")
                .totalStops(planItems.size())
                .completedStops(completed)
                .pendingStops(pending)
                .stops(planItems)
                .scheduleNotice(scheduleNotice)
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Logistics Core")
                        .model("day-planner-manifest-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis("Real-time shipments, routes, and vehicle assignments")
                        .prototypeEstimate(false)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }

    // ========================================================
    // B. Voice-Based Delivery Updates
    // ========================================================
    public VoiceUpdateDtos.ParseResponse parseVoiceUpdate(VoiceUpdateDtos.ParseRequest request, String userEmail) {
        Driver driver = getDriverForUser(userEmail, request.getDriverId());
        String text = request.getSpeechText() != null ? request.getSpeechText().trim() : "";

        String extractedShipmentId = null;
        ShipmentStatus proposedStatus = null;
        String remarks = null;
        boolean aiUsed = false;

        // Try extracting with AI if available
        if (aiClient.isAvailable() && text.length() > 5) {
            String sys = "You are a logistics voice command parser. The user is a delivery driver speaking a delivery update. " +
                    "Return ONLY valid JSON with keys: shipmentId (string or null), " +
                    "proposedStatus (one of: PENDING, SCHEDULED, ASSIGNED, IN_TRANSIT, OUT_FOR_DELIVERY, DELIVERED, FAILED_DELIVERY, DELAYED, CANCELLED, RETURNED, or null), " +
                    "remarks (string).";
            String prompt = "Driver speech: \"" + text + "\". Extract the shipment ID and status update.";
            Optional<String> aiRes = aiClient.prompt(sys, prompt);
            if (aiRes.isPresent()) {
                try {
                    String clean = aiRes.get().replaceAll("```json", "").replaceAll("```", "").trim();
                    JsonNode node = objectMapper.readTree(clean);
                    if (node.hasNonNull("shipmentId")) {
                        extractedShipmentId = node.get("shipmentId").asText().toUpperCase();
                    }
                    if (node.hasNonNull("proposedStatus")) {
                        try {
                            proposedStatus = ShipmentStatus.valueOf(node.get("proposedStatus").asText().toUpperCase());
                        } catch (IllegalArgumentException ignored) {}
                    }
                    if (node.hasNonNull("remarks")) {
                        remarks = node.get("remarks").asText();
                    }
                    aiUsed = true;
                } catch (Exception e) {
                    log.debug("AI output was not valid JSON, using deterministic parser fallback: {}", e.getMessage());
                }
            }
        }

        // Deterministic regex & keyword fallback
        if (extractedShipmentId == null) {
            Matcher m = SHIPMENT_PATTERN.matcher(text);
            if (m.find()) {
                extractedShipmentId = m.group().toUpperCase();
            } else {
                // If no ID mentioned, check driver's single active out-for-delivery or in-transit shipment
                List<Shipment> active = shipmentRepository.findAll().stream()
                        .filter(s -> driver.getId().equalsIgnoreCase(s.getDriverId()))
                        .filter(s -> s.getStatus() == ShipmentStatus.OUT_FOR_DELIVERY || s.getStatus() == ShipmentStatus.IN_TRANSIT)
                        .collect(Collectors.toList());
                if (active.size() == 1) {
                    extractedShipmentId = active.get(0).getId();
                }
            }
        }

        if (proposedStatus == null) {
            String lower = text.toLowerCase();
            if (lower.contains("delivered") || lower.contains("completed") || lower.contains("handed over") || lower.contains("drop done")) {
                proposedStatus = ShipmentStatus.DELIVERED;
            } else if (lower.contains("unavailable") || lower.contains("could not deliver") || lower.contains("failed") || lower.contains("nobody home") || lower.contains("door locked") || lower.contains("refused")) {
                proposedStatus = ShipmentStatus.FAILED_DELIVERY;
            } else if (lower.contains("out for delivery") || lower.contains("out for drop") || lower.contains("on the way")) {
                proposedStatus = ShipmentStatus.OUT_FOR_DELIVERY;
            } else if (lower.contains("delayed") || lower.contains("traffic") || lower.contains("puncture") || lower.contains("breakdown")) {
                proposedStatus = ShipmentStatus.DELAYED;
            } else if (lower.contains("in transit") || lower.contains("transit") || lower.contains("departed")) {
                proposedStatus = ShipmentStatus.IN_TRANSIT;
            }
        }

        if (remarks == null) {
            remarks = "Voice update: \"" + text + "\"";
        }

        Shipment shipment = extractedShipmentId != null ? shipmentRepository.findById(extractedShipmentId).orElse(null) : null;
        ShipmentStatus currentStatus = shipment != null ? shipment.getStatus() : null;

        boolean validTransition = false;
        String validationMessage;
        List<String> allowedTransitions = new ArrayList<>();

        if (shipment == null) {
            validationMessage = extractedShipmentId != null
                    ? "Shipment " + extractedShipmentId + " was not found in the FleetOps registry."
                    : "Could not identify which shipment this voice update refers to. Please specify shipment ID (e.g. SH-1001).";
        } else {
            // Verify driver permissions
            if (driver != null && shipment.getDriverId() != null && !driver.getId().equalsIgnoreCase(shipment.getDriverId())) {
                validationMessage = "Shipment " + shipment.getId() + " is assigned to another driver (" + shipment.getDriverId() + "). You are only authorized to update your own assignments.";
            } else {
                Set<ShipmentStatus> allowed = shipmentService.getAllowedTransitions(currentStatus);
                allowedTransitions = allowed.stream().map(Enum::name).collect(Collectors.toList());

                if (proposedStatus == null) {
                    validationMessage = "Identified shipment " + shipment.getId() + ", but could not determine the proposed status from speech. Allowed next transitions: " + allowedTransitions;
                } else if (currentStatus == proposedStatus) {
                    validationMessage = "Shipment " + shipment.getId() + " is already in status " + currentStatus + ". No change needed.";
                } else if (allowed.contains(proposedStatus)) {
                    validTransition = true;
                    validationMessage = "Proposed transition from " + currentStatus + " to " + proposedStatus + " is valid. Driver review and confirmation required before saving.";
                } else {
                    validationMessage = "Cannot transition from " + currentStatus + " to " + proposedStatus + ". Allowed transitions for this shipment: " + allowedTransitions;
                }
            }
        }

        return VoiceUpdateDtos.ParseResponse.builder()
                .originalTranscript(text)
                .identifiedShipmentId(extractedShipmentId)
                .currentStatus(currentStatus)
                .proposedStatus(proposedStatus)
                .remarks(remarks)
                .validTransition(validTransition)
                .validationMessage(validationMessage)
                .allowedTransitions(allowedTransitions)
                .confirmationRequired(true)
                .metadata(AiMetadata.builder()
                        .provider(aiUsed ? aiClient.getProviderName() : "FleetOps Speech NLP Engine")
                        .model(aiUsed ? aiClient.getModelName() : "voice-nlp-regex-v1")
                        .executionMode(aiUsed ? "AI_MODEL" : "DETERMINISTIC_ENGINE")
                        .dataBasis("Driver audio transcript and shipment state machine")
                        .prototypeEstimate(false)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }

    public Shipment confirmVoiceUpdate(VoiceUpdateDtos.ConfirmRequest request, String userEmail) {
        if (request.getShipmentId() == null || request.getConfirmedStatus() == null) {
            throw new BusinessRuleException("Shipment ID and confirmed status are required");
        }

        Driver driver = getDriverForUser(userEmail, null);
        Shipment shipment = shipmentService.getById(request.getShipmentId());
        assertDriverOwnsShipment(driver, shipment);

        String remarks = request.getRemarks() != null && !request.getRemarks().isBlank()
                ? request.getRemarks()
                : "Voice status update confirmed by driver " + driver.getName();

        return shipmentService.updateStatus(shipment.getId(), request.getConfirmedStatus(), remarks, "DRIVER");
    }

    // ========================================================
    // C. Delivery Exception Assistant
    // ========================================================
    public ExceptionAssistantDtos.ReportResponse reportException(ExceptionAssistantDtos.ReportRequest request, String userEmail) {
        Driver driver = getDriverForUser(userEmail, null);
        Shipment shipment = shipmentService.getById(request.getShipmentId());
        assertDriverOwnsShipment(driver, shipment);

        String issueType = request.getIssueType().toUpperCase().trim();
        String desc = request.getDriverDescription().trim();

        List<String> nextSteps = new ArrayList<>();
        String safetyAdvisory;

        switch (issueType) {
            case "BLOCKED_ROAD":
                nextSteps.add("Safely pull over in a legal stopping zone.");
                nextSteps.add("Do not attempt dangerous reversing or narrow alley detours.");
                nextSteps.add("Proceed to next scheduled stop in manifest if accessible, or await dispatcher reroute.");
                safetyAdvisory = "Prioritize vehicle clearance and pedestrian safety when navigating road blockages.";
                break;
            case "CUSTOMER_UNAVAILABLE":
                nextSteps.add("Place a phone call to the recipient using the FleetOps contact button.");
                nextSteps.add("Verify address number and door bell.");
                nextSteps.add("Do not leave consignment unattended without explicit written dispatch approval.");
                nextSteps.add("If unresolved within 5 minutes, mark as attempt 1 and hold for end-of-route retry or return.");
                safetyAdvisory = "Ensure vehicle remains locked and unattended packages are not exposed.";
                break;
            case "VEHICLE_ISSUE":
                nextSteps.add("Park vehicle safely away from active traffic and turn on hazard flashers.");
                nextSteps.add("Inspect basic warning indicators (coolant, tire pressure, fuel).");
                nextSteps.add("Remain with vehicle and provide exact GPS coordinates to dispatch.");
                nextSteps.add("Await dispatcher roadside assistance or recovery unit dispatch.");
                safetyAdvisory = "Do not attempt roadside repairs on active highways.";
                break;
            case "DAMAGED_PARCEL":
                nextSteps.add("Take clear photographs of the damage from multiple angles before moving parcel.");
                nextSteps.add("Do not force receiver acceptance if goods are visibly compromised.");
                nextSteps.add("Log damage notation and await dispatch return-to-hub authorization.");
                safetyAdvisory = "Handle damaged containers carefully to prevent hazardous substance spills or cuts.";
                break;
            default:
                nextSteps.add("Stay at current location safely.");
                nextSteps.add("Maintain communication with dispatch operations.");
                nextSteps.add("Await operational instructions before altering planned sequence.");
                safetyAdvisory = "Ensure personal safety and vehicle security at all times.";
                break;
        }

        String structuredSummary = "Driver " + driver.getName() + " reported " + issueType + " for shipment " + shipment.getId() +
                ". Description: " + desc;

        // Send alert notification to dispatchers via existing notification mechanism
        Notification n = notificationService.addNotification(
                NotificationType.SHIPMENT_DELAYED,
                "Driver Exception: " + issueType + " (" + shipment.getId() + ")",
                structuredSummary,
                shipment.getId(),
                null // Broadcast to dispatchers/admin
        );

        return ExceptionAssistantDtos.ReportResponse.builder()
                .shipmentId(shipment.getId())
                .customerName(shipment.getCustomerName())
                .destinationAddress(shipment.getDeliveryAddress())
                .issueType(issueType)
                .structuredSummary(structuredSummary)
                .suggestedSafeNextSteps(nextSteps)
                .dispatcherNotified(true)
                .notificationId(n.getId())
                .requiresDispatcherApproval(true)
                .safetyAdvisory(safetyAdvisory)
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Exception Assistant")
                        .model("operational-safety-rules-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis("Driver incident description and FleetOps carrier safety protocols")
                        .prototypeEstimate(false)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }

    // ========================================================
    // D. Smart Proof-of-Delivery Checker
    // ========================================================
    public SmartPodDtos.CheckResponse checkProofOfDelivery(SmartPodDtos.CheckRequest request) {
        List<String> missing = new ArrayList<>();

        boolean nameProvided = request.getReceiverName() != null && !request.getReceiverName().trim().isBlank();
        if (!nameProvided) {
            missing.add("Receiver full name is required");
        }

        boolean sigProvided = request.getSignatureBase64() != null && request.getSignatureBase64().trim().length() > 200;
        if (!sigProvided) {
            missing.add("Receiver digital signature is required");
        }

        boolean photoProvided = request.getProofPhotoBase64() != null && request.getProofPhotoBase64().trim().length() > 200;
        boolean phoneProvided = request.getReceiverPhone() != null && !request.getReceiverPhone().trim().isBlank();

        int score = 0;
        if (nameProvided) score += 40;
        if (sigProvided) score += 40;
        if (photoProvided) score += 10;
        if (phoneProvided) score += 10;

        boolean isComplete = nameProvided && sigProvided;
        String assessment = isComplete
                ? (score == 100
                ? "All primary and auxiliary proof fields are complete. Ready for instant submission."
                : "Required fields (signature and recipient name) are complete. Auxiliary phone/photo may optionally be supplied.")
                : "Proof of delivery is incomplete. Missing mandatory fields before submission can proceed.";

        return SmartPodDtos.CheckResponse.builder()
                .complete(isComplete)
                .missingFields(missing)
                .signatureProvided(sigProvided)
                .photoProvided(photoProvided)
                .readinessScorePercent(score)
                .readinessAssessment(assessment)
                .verificationDisclaimer("Notice: Smart POD checker verifies technical field presence, image encoding, and non-empty stroke completeness only. Identity and signatures are not biometrically or forensically verified.")
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Proof Validator")
                        .model("pod-smart-checker-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis("Mandatory POD contract specifications")
                        .prototypeEstimate(false)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }

    // ========================================================
    // E. Driver Safety and Fatigue Alerts
    // ========================================================
    @Transactional(readOnly = true)
    public DriverSafetyFatigueResponse getSafetyAndFatigueAlerts(String userEmail, String driverId) {
        Driver driver = getDriverForUser(userEmail, driverId);

        List<Shipment> shipments = shipmentRepository.findAll().stream()
                .filter(s -> driver.getId().equalsIgnoreCase(s.getDriverId()))
                .filter(s -> s.getStatus() != ShipmentStatus.CANCELLED && s.getStatus() != ShipmentStatus.RETURNED)
                .collect(Collectors.toList());

        List<Route> routes = routeRepository.findAll().stream()
                .filter(r -> driver.getId().equalsIgnoreCase(r.getDriverId()))
                .collect(Collectors.toList());

        Route activeRoute = routes.stream()
                .filter(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED)
                .findFirst()
                .orElse(routes.isEmpty() ? null : routes.get(0));

        int plannedStops = activeRoute != null && activeRoute.getStops() != null && !activeRoute.getStops().isEmpty()
                ? activeRoute.getStops().size()
                : shipments.size();

        double totalDistanceKm = activeRoute != null ? activeRoute.getTotalDistanceKm() : 0.0;
        int estimatedDurationMin = activeRoute != null ? activeRoute.getEstimatedDurationMin() : 0;
        if (estimatedDurationMin == 0 && totalDistanceKm > 0) {
            estimatedDurationMin = (int) Math.round((totalDistanceKm / 40.0) * 60.0);
        }

        double totalAssignedWeight = shipments.stream().mapToDouble(Shipment::getWeightKg).sum();

        List<String> factors = new ArrayList<>();
        String riskLevel = "NORMAL";
        boolean reviewRecommended = false;

        if (estimatedDurationMin >= 480) { // >= 8 hours
            factors.add("Estimated shift driving duration (" + (estimatedDurationMin / 60) + "h " + (estimatedDurationMin % 60) + "m) reaches continuous drive threshold.");
            riskLevel = "ELEVATED_FATIGUE_RISK";
            reviewRecommended = true;
        } else if (estimatedDurationMin >= 360) { // >= 6 hours
            factors.add("Planned route duration (" + (estimatedDurationMin / 60) + "h " + (estimatedDurationMin % 60) + "m) is moderately demanding.");
            if (!"ELEVATED_FATIGUE_RISK".equals(riskLevel)) riskLevel = "MODERATE_WORKLOAD";
        }

        if (plannedStops >= 12) {
            factors.add("High stop density (" + plannedStops + " planned delivery stops) increases cognitive and physical task switching.");
            riskLevel = "ELEVATED_FATIGUE_RISK";
            reviewRecommended = true;
        } else if (plannedStops >= 7) {
            factors.add("Manifest contains " + plannedStops + " delivery drops across the operational window.");
            if (!"ELEVATED_FATIGUE_RISK".equals(riskLevel)) riskLevel = "MODERATE_WORKLOAD";
        }

        if (totalDistanceKm > 200) {
            factors.add("Corridor distance of " + Math.round(totalDistanceKm) + " km involves extended highway transit.");
            if (!"ELEVATED_FATIGUE_RISK".equals(riskLevel)) riskLevel = "MODERATE_WORKLOAD";
        }

        if (factors.isEmpty()) {
            factors.add("Current schedule (" + plannedStops + " stops, " + Math.round(totalDistanceKm) + " km) is well within daily safety guidelines.");
        }

        String advisoryNote = "Operational advisory: Fatigue warnings are computed strictly from planned route stops, distance, and shift duration. They do not constitute a medical or physiological assessment. Mandatory 30-minute rest break recommended after every 4 hours of continuous driving.";

        return DriverSafetyFatigueResponse.builder()
                .driverId(driver.getId())
                .driverName(driver.getName())
                .plannedStopsCount(plannedStops)
                .totalDistanceKm(totalDistanceKm)
                .estimatedDurationMin(estimatedDurationMin)
                .currentAssignedWeightKg(totalAssignedWeight)
                .riskLevel(riskLevel)
                .contributingFactors(factors)
                .advisoryNote(advisoryNote)
                .dispatcherReviewRecommended(reviewRecommended)
                .metadata(AiMetadata.builder()
                        .provider("FleetOps Safety Monitor")
                        .model("workload-fatigue-model-v1")
                        .executionMode("DETERMINISTIC_ENGINE")
                        .dataBasis("Planned route stops, total distance km, and estimated duration")
                        .prototypeEstimate(true)
                        .generatedAt(LocalDateTime.now())
                        .build())
                .build();
    }
}
