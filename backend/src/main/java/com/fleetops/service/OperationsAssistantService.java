package com.fleetops.service;

import com.fleetops.ai.AiClient;
import com.fleetops.ai.AiMetadata;
import com.fleetops.dto.ai.NaturalLanguageQueryDtos;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OperationsAssistantService {

    private static final Pattern DRIVER_ID_PATTERN = Pattern.compile("\\b(?:DR|D)-[0-9A-Z-]+\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ROUTE_ID_PATTERN = Pattern.compile("\\bRT-[0-9A-Z-]+\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SHIPMENT_ID_PATTERN = Pattern.compile("\\bSH-[0-9A-Z-]+\\b", Pattern.CASE_INSENSITIVE);

    private static final List<String> ADMIN_FOLLOW_UPS = List.of(
            "Which vehicles are currently unavailable?",
            "Which areas had the most failed deliveries?",
            "How many shipments were delivered this month?",
            "How many active routes are currently running?"
    );

    private static final List<String> DISPATCHER_FOLLOW_UPS = List.of(
            "Which shipments are delayed?",
            "Which routes have incomplete deliveries?",
            "Which drivers are available for assignment?",
            "Which vehicles are available for my routes?"
    );

    private static final List<String> DRIVER_FOLLOW_UPS = List.of(
            "Which routes are assigned to me?",
            "How many shipments are pending for me?",
            "Which delivery should I complete next?",
            "What is the status of my assigned deliveries?"
    );

    private final UserRepository userRepository;
    private final ShipmentRepository shipmentRepository;
    private final VehicleRepository vehicleRepository;
    private final DriverRepository driverRepository;
    private final RouteRepository routeRepository;
    private final DeliveryRepository deliveryRepository;
    private final NotificationService notificationService;
    private final DriverService driverService;
    private final AiClient aiClient;

    public NaturalLanguageQueryDtos.Response answerAuthenticatedQuery(NaturalLanguageQueryDtos.Request request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return answerAuthenticatedQuery(request, authentication, null);
    }

    public NaturalLanguageQueryDtos.Response answerAuthenticatedQuery(
            NaturalLanguageQueryDtos.Request request,
            UserDetails userDetails,
            Role requiredMinimumScope
    ) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String email = null;
        if (userDetails != null && userDetails.getUsername() != null && !userDetails.getUsername().isBlank()) {
            email = userDetails.getUsername();
        } else if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            email = auth.getName();
        }
        return answerForEmail(request, email, requiredMinimumScope);
    }

    public NaturalLanguageQueryDtos.Response answerAuthenticatedQuery(
            NaturalLanguageQueryDtos.Request request,
            Authentication authentication,
            Role requiredMinimumScope
    ) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) {
            throw new AuthenticationCredentialsNotFoundException("Authentication required to query operations assistant.");
        }
        return answerForEmail(request, authentication.getName(), requiredMinimumScope);
    }

    private NaturalLanguageQueryDtos.Response answerForEmail(
            NaturalLanguageQueryDtos.Request request,
            String email,
            Role requiredMinimumScope
    ) {
        if (email == null || email.isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Authentication required to query operations assistant.");
        }

        User user = userRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new AccessDeniedException("Authenticated user account was not found."));

        if (!user.isActive() || user.getRole() == null) {
            throw new AccessDeniedException("User account is inactive or lacks an assigned role.");
        }

        Role actualRole = user.getRole();
        if (requiredMinimumScope == Role.ADMIN && !actualRole.isAdminLevel()) {
            throw new AccessDeniedException("Access denied: Administrator role is required for this endpoint.");
        }
        if (requiredMinimumScope == Role.DISPATCHER && actualRole != Role.DISPATCHER && !actualRole.isAdminLevel()) {
            throw new AccessDeniedException("Access denied: Dispatcher or Administrator role is required for this endpoint.");
        }

        return switch (actualRole) {
            case SUPER_ADMIN, ADMIN -> answerAsAdmin(request);
            case DISPATCHER -> answerAsDispatcher(request);
            case DRIVER -> answerAsDriver(request, user);
        };
    }

    public NaturalLanguageQueryDtos.Response answerAsRole(
            NaturalLanguageQueryDtos.Request request,
            Role role,
            String userEmail
    ) {
        return switch (role) {
            case SUPER_ADMIN, ADMIN -> answerAsAdmin(request);
            case DISPATCHER -> answerAsDispatcher(request);
            case DRIVER -> {
                User user = userEmail != null ? userRepository.findByEmailIgnoreCase(userEmail).orElse(null) : null;
                yield answerAsDriver(request, user, userEmail);
            }
        };
    }

    // =========================================================================
    // ADMIN SCOPE
    // =========================================================================
    public NaturalLanguageQueryDtos.Response answerAsAdmin(NaturalLanguageQueryDtos.Request request) {
        String query = normalizeQuery(request);
        if (query.isBlank()) {
            return emptyQueryResponse(query, Role.ADMIN, ADMIN_FOLLOW_UPS);
        }

        String lower = query.toLowerCase();
        List<Shipment> shipments = safeList(shipmentRepository.findAll());
        List<Vehicle> vehicles = safeList(vehicleRepository.findAll());
        List<Driver> drivers = safeList(driverRepository.findAll());
        List<Route> routes = safeList(routeRepository.findAll());
        List<Delivery> deliveries = safeList(deliveryRepository.findAll());

        if (isFailedDeliveryIntent(lower)) {
            return buildFailedDeliveriesResponse(query, Role.ADMIN, shipments, deliveries, routes, ADMIN_FOLLOW_UPS);
        }
        if (isUnavailableVehicleIntent(lower)) {
            return buildUnavailableVehiclesResponse(query, Role.ADMIN, vehicles, ADMIN_FOLLOW_UPS);
        }
        if (isAvailableVehicleIntent(lower)) {
            return buildAvailableVehiclesResponse(query, Role.ADMIN, vehicles, ADMIN_FOLLOW_UPS);
        }
        if (isLowUtilizationIntent(lower)) {
            return buildUtilizationResponse(query, Role.ADMIN, vehicles, ADMIN_FOLLOW_UPS);
        }
        if (isMonthlyDeliveredIntent(lower)) {
            return buildMonthlyDeliveredResponse(query, Role.ADMIN, shipments, deliveries, ADMIN_FOLLOW_UPS);
        }
        if (isActiveRoutesIntent(lower)) {
            return buildActiveRoutesResponse(query, Role.ADMIN, routes, ADMIN_FOLLOW_UPS);
        }
        if (isIncompleteRoutesIntent(lower)) {
            return buildIncompleteRoutesResponse(query, Role.ADMIN, routes, deliveries, shipments, ADMIN_FOLLOW_UPS);
        }
        if (isRoutesAttentionIntent(lower)) {
            return buildRoutesNeedingAttentionResponse(query, Role.ADMIN, routes, shipments, drivers, vehicles, ADMIN_FOLLOW_UPS);
        }
        if (isDelayedShipmentIntent(lower)) {
            return buildDelayedShipmentsResponse(query, Role.ADMIN, shipments, ADMIN_FOLLOW_UPS);
        }
        if (isAttentionShipmentIntent(lower)) {
            return buildAttentionShipmentsResponse(query, Role.ADMIN, shipments, ADMIN_FOLLOW_UPS);
        }
        if (isAvailableDriversIntent(lower)) {
            return buildAvailableDriversResponse(query, Role.ADMIN, drivers, ADMIN_FOLLOW_UPS);
        }

        String contextSummary = buildFleetSummaryContext(shipments, vehicles, drivers, routes, deliveries);
        String fallbackAnswer = "FleetOps tracks " + shipments.size() + " shipment(s), " + vehicles.size()
                + " vehicle(s), " + drivers.size() + " driver(s), and " + routes.size()
                + " route(s). Ask about unavailable vehicles, failed deliveries by area, shipments needing attention, "
                + "monthly deliveries, vehicle utilization, available drivers, or active routes.";

        return buildGeneralOrLlmResponse(
                query,
                request.getHistory(),
                Role.ADMIN,
                "Fleet-wide operational registry",
                contextSummary,
                fallbackAnswer,
                "You are FleetOps Admin Operations Assistant. Answer strictly from the verified FleetOps database summary provided. Never fabricate IDs, counts, driver names, or areas. If data is missing, state that clearly.",
                ADMIN_FOLLOW_UPS
        );
    }

    // =========================================================================
    // DISPATCHER SCOPE
    // =========================================================================
    public NaturalLanguageQueryDtos.Response answerAsDispatcher(NaturalLanguageQueryDtos.Request request) {
        String query = normalizeQuery(request);
        if (query.isBlank()) {
            return emptyQueryResponse(query, Role.DISPATCHER, DISPATCHER_FOLLOW_UPS);
        }

        String lower = query.toLowerCase();
        enforceDispatcherScope(lower);

        List<Shipment> shipments = safeList(shipmentRepository.findAll());
        List<Vehicle> vehicles = safeList(vehicleRepository.findAll());
        List<Driver> drivers = safeList(driverRepository.findAll());
        List<Route> routes = safeList(routeRepository.findAll());
        List<Delivery> deliveries = safeList(deliveryRepository.findAll());

        if (isDelayedShipmentIntent(lower)) {
            return buildDelayedShipmentsResponse(query, Role.DISPATCHER, shipments, DISPATCHER_FOLLOW_UPS);
        }
        if (isAvailableDriversIntent(lower)) {
            return buildAvailableDriversResponse(query, Role.DISPATCHER, drivers, DISPATCHER_FOLLOW_UPS);
        }
        if (isIncompleteRoutesIntent(lower)) {
            return buildIncompleteRoutesResponse(query, Role.DISPATCHER, routes, deliveries, shipments, DISPATCHER_FOLLOW_UPS);
        }
        if (isFailedDeliveryIntent(lower)) {
            return buildFailedDeliveriesResponse(query, Role.DISPATCHER, shipments, deliveries, routes, DISPATCHER_FOLLOW_UPS);
        }
        if (isAvailableVehicleIntent(lower)) {
            return buildAvailableVehiclesResponse(query, Role.DISPATCHER, vehicles, DISPATCHER_FOLLOW_UPS);
        }
        if (isUnavailableVehicleIntent(lower)) {
            return buildUnavailableVehiclesResponse(query, Role.DISPATCHER, vehicles, DISPATCHER_FOLLOW_UPS);
        }
        if (isRoutesAttentionIntent(lower)) {
            return buildRoutesNeedingAttentionResponse(query, Role.DISPATCHER, routes, shipments, drivers, vehicles, DISPATCHER_FOLLOW_UPS);
        }
        if (isActiveRoutesIntent(lower)) {
            return buildActiveRoutesResponse(query, Role.DISPATCHER, routes, DISPATCHER_FOLLOW_UPS);
        }
        if (isAttentionShipmentIntent(lower)) {
            return buildAttentionShipmentsResponse(query, Role.DISPATCHER, shipments, DISPATCHER_FOLLOW_UPS);
        }

        long delayedCount = shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).count();
        long availableVehiclesCount = vehicles.stream().filter(v -> v.getStatus() == VehicleStatus.AVAILABLE).count();
        long availableDriversCount = drivers.stream().filter(d -> d.getStatus() == DriverStatus.AVAILABLE).count();
        long activeRoutesCount = routes.stream().filter(r -> r.getStatus() == RouteStatus.ACTIVE).count();

        String contextSummary = "Dispatcher Scope Snapshot: "
                + "Active Routes=" + activeRoutesCount
                + ", Planned Routes=" + routes.stream().filter(r -> r.getStatus() == RouteStatus.PLANNED).count()
                + ", Delayed Shipments=" + delayedCount
                + ", Failed Shipments=" + shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.FAILED_DELIVERY).count()
                + ", Available Vehicles=" + availableVehiclesCount
                + ", Available Drivers=" + availableDriversCount
                + ", Pending Deliveries=" + deliveries.stream().filter(d -> d.getStatus() != DeliveryStatus.DELIVERED && d.getStatus() != DeliveryStatus.RETURNED).count();

        String fallbackAnswer = "Dispatch snapshot: " + activeRoutesCount + " active route(s), " + delayedCount
                + " delayed shipment(s), " + availableVehiclesCount + " available vehicle(s), and "
                + availableDriversCount + " available driver(s). Ask about delayed shipments, incomplete routes, "
                + "failed deliveries, or available drivers/vehicles.";

        return buildGeneralOrLlmResponse(
                query,
                request.getHistory(),
                Role.DISPATCHER,
                "Dispatcher operations scope (routes, assignments, shipments, deliveries)",
                contextSummary,
                fallbackAnswer,
                "You are FleetOps Dispatcher Operations Assistant. Answer only within dispatcher operational scope (routes, assignments, vehicles, drivers, shipments, delivery exceptions). Never invent facts or expose admin user/audit data.",
                DISPATCHER_FOLLOW_UPS
        );
    }

    // =========================================================================
    // DRIVER SCOPE
    // =========================================================================
    public NaturalLanguageQueryDtos.Response answerAsDriver(NaturalLanguageQueryDtos.Request request, User user) {
        return answerAsDriver(request, user, user != null ? user.getEmail() : null);
    }

    private NaturalLanguageQueryDtos.Response answerAsDriver(
            NaturalLanguageQueryDtos.Request request,
            User user,
            String fallbackEmail
    ) {
        String email = user != null ? user.getEmail() : fallbackEmail;
        Driver ownDriver = email != null ? driverService.findByEmail(email) : null;
        if (ownDriver == null) {
            throw new ResourceNotFoundException("Driver profile not found for this account.");
        }

        if (request.getDriverId() != null && !request.getDriverId().isBlank()
                && !ownDriver.getId().equalsIgnoreCase(request.getDriverId().trim())) {
            throw new AccessDeniedException(
                    "Access denied: Drivers are only authorized to query their own assigned routes and deliveries.");
        }

        String query = normalizeQuery(request);
        if (query.isBlank()) {
            return emptyQueryResponse(query, Role.DRIVER, DRIVER_FOLLOW_UPS);
        }

        String lower = query.toLowerCase();
        enforceDriverScope(query, lower, ownDriver, user);

        List<Route> ownRoutes = safeList(routeRepository.findByDriverId(ownDriver.getId())).stream()
                .sorted(Comparator.comparing(Route::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
        List<Shipment> ownShipments = safeList(shipmentRepository.findByDriverId(ownDriver.getId())).stream()
                .sorted(Comparator.comparing(Shipment::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
        List<Delivery> ownDeliveries = safeList(deliveryRepository.findByDriverId(ownDriver.getId())).stream()
                .sorted(Comparator.comparing(Delivery::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
        List<Notification> ownNotifications = email != null
                ? safeList(notificationService.getAll(email))
                : Collections.emptyList();

        if (isDriverNotificationsIntent(lower)) {
            return buildDriverNotificationsResponse(query, ownDriver, ownNotifications);
        }
        if (isDriverNextDeliveryIntent(lower)) {
            return buildDriverNextDeliveryResponse(query, ownDriver, ownRoutes, ownShipments, ownDeliveries);
        }
        if (isDriverFailedIntent(lower)) {
            return buildDriverFailedResponse(query, ownDriver, ownShipments, ownDeliveries);
        }
        if (isDriverRoutesIntent(lower)) {
            return buildDriverRoutesResponse(query, ownDriver, ownRoutes);
        }
        if (isDriverPendingShipmentsIntent(lower)) {
            return buildDriverPendingShipmentsResponse(query, ownDriver, ownShipments);
        }
        if (isDriverDeliveryStatusIntent(lower)) {
            return buildDriverDeliveryStatusResponse(query, ownDriver, ownDeliveries, ownShipments);
        }
        if (lower.contains("vehicle") || lower.contains("truck") || lower.contains("van")) {
            return buildDriverVehicleResponse(query, ownDriver, ownRoutes);
        }

        long activeRouteCount = ownRoutes.stream()
                .filter(r -> r.getStatus() == RouteStatus.ACTIVE || r.getStatus() == RouteStatus.PLANNED)
                .count();
        long pendingShipmentCount = ownShipments.stream()
                .filter(s -> isPendingShipmentStatus(s.getStatus()))
                .count();

        String contextSummary = "Driver " + ownDriver.getName() + " (" + ownDriver.getId() + ") Scope: "
                + "Assigned Routes=" + ownRoutes.size() + " (Active/Planned=" + activeRouteCount + "), "
                + "Assigned Shipments=" + ownShipments.size() + " (Pending=" + pendingShipmentCount + "), "
                + "Deliveries=" + ownDeliveries.size() + ", "
                + "Unread Notifications=" + ownNotifications.stream().filter(n -> !n.isRead()).count();

        String fallbackAnswer = "Driver summary for " + ownDriver.getName() + " (" + ownDriver.getId() + "): "
                + ownRoutes.size() + " assigned route(s) (" + activeRouteCount + " active/planned), "
                + pendingShipmentCount + " pending shipment(s), and " + ownDeliveries.size()
                + " delivery record(s). Ask about your assigned routes, pending shipments, next delivery, or delivery status.";

        return buildGeneralOrLlmResponse(
                query,
                request.getHistory(),
                Role.DRIVER,
                "Driver self-scoped records (" + ownDriver.getId() + ")",
                contextSummary,
                fallbackAnswer,
                "You are FleetOps Driver Assistant for driver " + ownDriver.getId() + ". Answer strictly using only this driver's own records provided in the context. Never mention or guess other drivers' records.",
                DRIVER_FOLLOW_UPS
        );
    }

    // =========================================================================
    // ROLE SCOPE GUARDS
    // =========================================================================
    private void enforceDispatcherScope(String lower) {
        if (containsAny(lower,
                "audit log", "audit trail", "user management", "all users", "list users",
                "user list", "reset password", "password hash", "system settings",
                "admin account", "create user", "deactivate user")) {
            throw new AccessDeniedException(
                    "Access denied: Dispatchers are not authorized to access user administration or system audit records.");
        }
    }

    private void enforceDriverScope(String query, String lower, Driver ownDriver, User user) {
        // 1. Reject explicit references to another driver's ID (e.g. D-01, D-02, DR-002)
        Matcher driverMatcher = DRIVER_ID_PATTERN.matcher(query);
        while (driverMatcher.find()) {
            String mentionedId = driverMatcher.group().trim();
            boolean matchesOwnDriver = mentionedId.equalsIgnoreCase(ownDriver.getId());
            boolean matchesOwnUser = user != null && mentionedId.equalsIgnoreCase(user.getId());
            if (!matchesOwnDriver && !matchesOwnUser) {
                throw new AccessDeniedException(
                        "Access denied: Drivers are not authorized to access another driver's private routes or records.");
            }
        }

        // 2. Reject explicit references to routes owned by another driver
        Matcher routeMatcher = ROUTE_ID_PATTERN.matcher(query);
        while (routeMatcher.find()) {
            String routeId = routeMatcher.group().trim().toUpperCase();
            Route route = routeRepository.findById(routeId).orElse(null);
            if (route != null && (route.getDriverId() == null || !ownDriver.getId().equalsIgnoreCase(route.getDriverId()))) {
                throw new AccessDeniedException(
                        "Access denied: Route " + routeId + " is not assigned to your driver account.");
            }
        }

        // 3. Reject explicit references to shipments owned by another driver
        Matcher shipmentMatcher = SHIPMENT_ID_PATTERN.matcher(query);
        while (shipmentMatcher.find()) {
            String shipmentId = shipmentMatcher.group().trim().toUpperCase();
            Shipment shipment = shipmentRepository.findById(shipmentId).orElse(null);
            if (shipment != null && (shipment.getDriverId() == null || !ownDriver.getId().equalsIgnoreCase(shipment.getDriverId()))) {
                throw new AccessDeniedException(
                        "Access denied: Shipment " + shipmentId + " is not assigned to your driver account.");
            }
        }

        // 4. Reject fleet-wide / other-driver / admin-only queries
        if (containsAny(lower,
                "other driver", "another driver", "all drivers", "every driver", "driver list",
                "other route", "another route", "all routes", "every route",
                "other shipment", "another shipment", "all shipments", "every shipment",
                "fleet-wide", "fleet wide", "unavailable vehicle", "all vehicles",
                "audit log", "all users", "user management", "system settings",
                "private route", "someone else")) {
            throw new AccessDeniedException(
                    "Access denied: Drivers can only query their own assigned routes, shipments, deliveries, and notifications.");
        }
    }

    // =========================================================================
    // SHARED & ADMIN/DISPATCHER QUERY BUILDERS
    // =========================================================================
    private NaturalLanguageQueryDtos.Response buildUnavailableVehiclesResponse(
            String query,
            Role role,
            List<Vehicle> vehicles,
            List<String> followUps
    ) {
        List<Vehicle> unavailable = vehicles.stream()
                .filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE || v.getStatus() == VehicleStatus.INACTIVE)
                .collect(Collectors.toList());

        List<Map<String, Object>> records = unavailable.stream().map(v -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", v.getId());
            m.put("registration", v.getRegistrationNumber());
            m.put("model", joinNonBlank(v.getManufacturer(), v.getModel()));
            m.put("type", v.getType() != null ? v.getType().name() : "");
            m.put("status", v.getStatus().name());
            m.put("lastMaintenance", v.getLastMaintenance());
            return m;
        }).collect(Collectors.toList());

        String answer = unavailable.isEmpty()
                ? "No unavailable vehicles were found in the available records. All " + vehicles.size() + " vehicle(s) are active or available."
                : "There are " + unavailable.size() + " vehicle(s) currently unavailable: "
                        + unavailable.stream()
                        .map(v -> v.getRegistrationNumber() + " (" + v.getStatus().name() + ")")
                        .collect(Collectors.joining(", ")) + ".";

        return buildResponse(query, answer, "Vehicles with status UNDER_MAINTENANCE or INACTIVE",
                role, unavailable.size(), records, followUps, false);
    }

    private NaturalLanguageQueryDtos.Response buildAvailableVehiclesResponse(
            String query,
            Role role,
            List<Vehicle> vehicles,
            List<String> followUps
    ) {
        List<Vehicle> available = vehicles.stream()
                .filter(v -> v.getStatus() == VehicleStatus.AVAILABLE)
                .collect(Collectors.toList());

        List<Map<String, Object>> records = available.stream().map(v -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", v.getId());
            m.put("registration", v.getRegistrationNumber());
            m.put("type", v.getType() != null ? v.getType().name() : "");
            m.put("remainingWeightKg", Math.max(0, Math.round((v.getMaxWeightKg() - v.getCurrentWeightKg()) * 10.0) / 10.0));
            m.put("remainingVolumeM3", Math.max(0, Math.round((v.getMaxVolumeM3() - v.getCurrentVolumeM3()) * 10.0) / 10.0));
            m.put("status", v.getStatus().name());
            return m;
        }).collect(Collectors.toList());

        String answer = available.isEmpty()
                ? "No vehicles are currently marked AVAILABLE in the fleet records."
                : "There are " + available.size() + " vehicle(s) available for route assignment: "
                        + available.stream()
                        .map(v -> v.getRegistrationNumber() + " (" + (v.getType() != null ? v.getType().name() : "VEHICLE")
                                + ", " + Math.max(0, Math.round(v.getMaxWeightKg() - v.getCurrentWeightKg())) + " kg free)")
                        .limit(8)
                        .collect(Collectors.joining(", ")) + ".";

        return buildResponse(query, answer, "Vehicles with status AVAILABLE",
                role, available.size(), records, followUps, false);
    }

    private NaturalLanguageQueryDtos.Response buildFailedDeliveriesResponse(
            String query,
            Role role,
            List<Shipment> shipments,
            List<Delivery> deliveries,
            List<Route> routes,
            List<String> followUps
    ) {
        Map<String, String> stopCityByShipmentId = new HashMap<>();
        for (Route r : routes) {
            if (r.getStops() == null) continue;
            for (RouteStop stop : r.getStops()) {
                if (stop.getShipmentId() != null && stop.getCity() != null && !stop.getCity().isBlank()) {
                    stopCityByShipmentId.putIfAbsent(stop.getShipmentId().toUpperCase(), stop.getCity().trim());
                }
            }
        }

        Map<String, Shipment> shipmentsById = shipments.stream()
                .filter(s -> s.getId() != null)
                .collect(Collectors.toMap(s -> s.getId().toUpperCase(), s -> s, (a, b) -> a));

        List<Map<String, Object>> records = new ArrayList<>();
        Set<String> seenShipmentIds = new HashSet<>();

        for (Delivery d : deliveries) {
            if (d.getStatus() == DeliveryStatus.FAILED || d.getStatus() == DeliveryStatus.RETURNED) {
                Shipment linked = d.getShipmentId() != null ? shipmentsById.get(d.getShipmentId().toUpperCase()) : null;
                if (d.getShipmentId() != null) {
                    seenShipmentIds.add(d.getShipmentId().toUpperCase());
                }
                String area = resolveArea(
                        d.getDestinationCity(),
                        d.getShipmentId() != null ? stopCityByShipmentId.get(d.getShipmentId().toUpperCase()) : null,
                        d.getDestinationAddress() != null ? d.getDestinationAddress() : (linked != null ? linked.getDeliveryAddress() : null)
                );
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("deliveryId", d.getId());
                m.put("shipmentId", d.getShipmentId());
                m.put("area", area);
                m.put("address", d.getDestinationAddress() != null ? d.getDestinationAddress() : (linked != null ? linked.getDeliveryAddress() : ""));
                m.put("status", d.getStatus().name());
                m.put("failureReason", d.getFailureReason() != null ? d.getFailureReason() : "");
                records.add(m);
            }
        }

        for (Shipment s : shipments) {
            if (s.getStatus() == ShipmentStatus.FAILED_DELIVERY
                    && (s.getId() == null || !seenShipmentIds.contains(s.getId().toUpperCase()))) {
                String area = resolveArea(
                        null,
                        s.getId() != null ? stopCityByShipmentId.get(s.getId().toUpperCase()) : null,
                        s.getDeliveryAddress()
                );
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("shipmentId", s.getId());
                m.put("customer", s.getCustomerName());
                m.put("area", area);
                m.put("address", s.getDeliveryAddress());
                m.put("status", s.getStatus().name());
                records.add(m);
            }
        }

        if (records.isEmpty()) {
            return buildResponse(query,
                    "No failed deliveries were found in the available records.",
                    "Failed deliveries & shipments (FAILED / RETURNED / FAILED_DELIVERY)",
                    role, 0, Collections.emptyList(), followUps, false);
        }

        Map<String, Long> countsByArea = new LinkedHashMap<>();
        Map<String, String> displayNames = new HashMap<>();
        for (Map<String, Object> rec : records) {
            String rawArea = String.valueOf(rec.getOrDefault("area", "Unspecified Area"));
            String key = rawArea.trim().toLowerCase();
            displayNames.putIfAbsent(key, rawArea);
            countsByArea.merge(key, 1L, Long::sum);
        }

        List<Map.Entry<String, Long>> rankedAreas = countsByArea.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .collect(Collectors.toList());

        String areaSummary = rankedAreas.stream()
                .limit(5)
                .map(e -> displayNames.get(e.getKey()) + " (" + e.getValue() + ")")
                .collect(Collectors.joining(", "));

        String topArea = displayNames.get(rankedAreas.get(0).getKey());
        long topCount = rankedAreas.get(0).getValue();

        String answer = "Across " + records.size() + " failed delivery record(s), " + topArea
                + " had the highest count (" + topCount + "). Breakdown by area: " + areaSummary + ".";

        return buildResponse(query, answer,
                "Failed deliveries grouped by destination area",
                role, records.size(), records, followUps, false);
    }

    private NaturalLanguageQueryDtos.Response buildDelayedShipmentsResponse(
            String query,
            Role role,
            List<Shipment> shipments,
            List<String> followUps
    ) {
        LocalDate today = LocalDate.now();
        List<Shipment> delayed = shipments.stream()
                .filter(s -> s.getStatus() == ShipmentStatus.DELAYED
                        || (s.getExpectedDeliveryDate() != null
                        && s.getExpectedDeliveryDate().isBefore(today)
                        && isPendingShipmentStatus(s.getStatus())))
                .collect(Collectors.toList());

        List<Map<String, Object>> records = delayed.stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.getId());
            m.put("customer", s.getCustomerName());
            m.put("destination", s.getDeliveryAddress());
            m.put("priority", s.getPriority() != null ? s.getPriority().name() : "");
            m.put("status", s.getStatus().name());
            m.put("expectedDate", s.getExpectedDeliveryDate() != null ? s.getExpectedDeliveryDate().toString() : "N/A");
            return m;
        }).collect(Collectors.toList());

        String answer = delayed.isEmpty()
                ? "No delayed shipments were found in the available records."
                : "There are " + delayed.size() + " delayed or overdue shipment(s): "
                        + delayed.stream()
                        .map(s -> s.getId() + " (" + s.getCustomerName() + ", " + s.getStatus().name() + ")")
                        .limit(8)
                        .collect(Collectors.joining(", ")) + ".";

        return buildResponse(query, answer, "Delayed or overdue shipments",
                role, delayed.size(), records, followUps, false);
    }

    private NaturalLanguageQueryDtos.Response buildAttentionShipmentsResponse(
            String query,
            Role role,
            List<Shipment> shipments,
            List<String> followUps
    ) {
        LocalDate today = LocalDate.now();
        List<Shipment> attention = shipments.stream()
                .filter(s -> isPendingShipmentStatus(s.getStatus()) || s.getStatus() == ShipmentStatus.FAILED_DELIVERY)
                .filter(s -> s.getStatus() == ShipmentStatus.DELAYED
                        || s.getStatus() == ShipmentStatus.FAILED_DELIVERY
                        || s.getPriority() == ShipmentPriority.URGENT
                        || (s.getExpectedDeliveryDate() != null && !s.getExpectedDeliveryDate().isAfter(today)))
                .collect(Collectors.toList());

        List<Map<String, Object>> records = attention.stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", s.getId());
            m.put("customer", s.getCustomerName());
            m.put("priority", s.getPriority() != null ? s.getPriority().name() : "");
            m.put("status", s.getStatus().name());
            m.put("expectedDate", s.getExpectedDeliveryDate() != null ? s.getExpectedDeliveryDate().toString() : "N/A");
            return m;
        }).collect(Collectors.toList());

        String answer = attention.isEmpty()
                ? "No shipments currently require urgent attention today."
                : "Found " + attention.size() + " shipment(s) needing attention: "
                        + attention.stream()
                        .map(s -> s.getId() + " (" + s.getPriority() + ", " + s.getStatus() + ")")
                        .limit(8)
                        .collect(Collectors.joining(", "))
                        + (attention.size() > 8 ? " and " + (attention.size() - 8) + " more." : ".");

        return buildResponse(query, answer, "Shipments delayed, failed, urgent, or due today",
                role, attention.size(), records, followUps, false);
    }

    private NaturalLanguageQueryDtos.Response buildAvailableDriversResponse(
            String query,
            Role role,
            List<Driver> drivers,
            List<String> followUps
    ) {
        List<Driver> available = drivers.stream()
                .filter(d -> d.getStatus() == DriverStatus.AVAILABLE)
                .filter(d -> d.getVerificationStatus() == null
                        || d.getVerificationStatus() == DriverVerificationStatus.VERIFIED)
                .collect(Collectors.toList());

        List<Map<String, Object>> records = available.stream().map(d -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId());
            m.put("name", d.getName());
            m.put("city", d.getCity());
            m.put("status", d.getStatus().name());
            m.put("experienceYears", d.getExperienceYears());
            return m;
        }).collect(Collectors.toList());

        String answer = available.isEmpty()
                ? "There are currently 0 drivers available for assignment out of " + drivers.size() + " registered driver(s)."
                : "There are " + available.size() + " driver(s) currently AVAILABLE for assignment (out of "
                        + drivers.size() + " total): "
                        + available.stream()
                        .map(d -> d.getName() + " (" + d.getId() + ")")
                        .limit(8)
                        .collect(Collectors.joining(", ")) + ".";

        return buildResponse(query, answer, "Drivers with status AVAILABLE",
                role, available.size(), records, followUps, false);
    }

    private NaturalLanguageQueryDtos.Response buildMonthlyDeliveredResponse(
            String query,
            Role role,
            List<Shipment> shipments,
            List<Delivery> deliveries,
            List<String> followUps
    ) {
        YearMonth currentMonth = YearMonth.now();
        List<Map<String, Object>> records = new ArrayList<>();
        Set<String> countedShipmentIds = new HashSet<>();

        for (Delivery d : deliveries) {
            if (d.getStatus() == DeliveryStatus.DELIVERED) {
                LocalDateTime ts = d.getDeliveryDate() != null ? d.getDeliveryDate() : d.getCreatedAt();
                if (ts != null && YearMonth.from(ts).equals(currentMonth)) {
                    if (d.getShipmentId() != null) {
                        countedShipmentIds.add(d.getShipmentId().toUpperCase());
                    }
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("deliveryId", d.getId());
                    m.put("shipmentId", d.getShipmentId());
                    m.put("receiver", d.getReceiverName());
                    m.put("city", d.getDestinationCity());
                    m.put("deliveredAt", ts.toLocalDate().toString());
                    records.add(m);
                }
            }
        }

        for (Shipment s : shipments) {
            if (s.getStatus() == ShipmentStatus.DELIVERED
                    && (s.getId() == null || !countedShipmentIds.contains(s.getId().toUpperCase()))) {
                LocalDateTime ts = s.getUpdatedAt() != null ? s.getUpdatedAt() : s.getCreatedAt();
                if (ts != null && YearMonth.from(ts).equals(currentMonth)) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("shipmentId", s.getId());
                    m.put("customer", s.getCustomerName());
                    m.put("destination", s.getDeliveryAddress());
                    m.put("deliveredAt", ts.toLocalDate().toString());
                    records.add(m);
                }
            }
        }

        long totalDeliveredAllTime = shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELIVERED).count();
        String answer = records.isEmpty()
                ? "No shipments were recorded as delivered in " + currentMonth + " in the available records."
                : records.size() + " shipment(s) were delivered this month (" + currentMonth + "). "
                        + "All-time delivered shipments in registry: " + totalDeliveredAllTime + ".";

        return buildResponse(query, answer, "Deliveries and shipments completed in " + currentMonth,
                role, records.size(), records, followUps, false);
    }

    private NaturalLanguageQueryDtos.Response buildUtilizationResponse(
            String query,
            Role role,
            List<Vehicle> vehicles,
            List<String> followUps
    ) {
        if (vehicles.isEmpty()) {
            return buildResponse(query, "No vehicles were found in the available records.",
                    "Fleet vehicle utilization", role, 0, Collections.emptyList(), followUps, false);
        }

        boolean askingLow = query.toLowerCase().contains("low") || query.toLowerCase().contains("under");
        List<Vehicle> activeFleet = vehicles.stream()
                .filter(v -> v.getStatus() != VehicleStatus.INACTIVE && v.getStatus() != VehicleStatus.UNDER_MAINTENANCE)
                .collect(Collectors.toList());

        List<Vehicle> lowUtil = activeFleet.stream()
                .filter(v -> weightUtilizationPct(v) < 25.0 && volumeUtilizationPct(v) < 25.0)
                .collect(Collectors.toList());

        double avgWeight = activeFleet.stream().mapToDouble(this::weightUtilizationPct).average().orElse(0.0);
        List<Vehicle> targetList = askingLow ? lowUtil : activeFleet;

        List<Map<String, Object>> records = targetList.stream().map(v -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", v.getId());
            m.put("registration", v.getRegistrationNumber());
            m.put("status", v.getStatus().name());
            m.put("weightUtilizationPct", Math.round(weightUtilizationPct(v) * 10.0) / 10.0);
            m.put("volumeUtilizationPct", Math.round(volumeUtilizationPct(v) * 10.0) / 10.0);
            m.put("currentWeightKg", v.getCurrentWeightKg());
            m.put("maxWeightKg", v.getMaxWeightKg());
            return m;
        }).collect(Collectors.toList());

        String answer;
        if (askingLow) {
            answer = lowUtil.isEmpty()
                    ? "No active vehicles currently have low utilization (<25% load). Fleet average weight utilization is "
                            + Math.round(avgWeight * 10.0) / 10.0 + "%."
                    : lowUtil.size() + " active vehicle(s) currently have low utilization (<25% weight & volume load): "
                            + lowUtil.stream()
                            .map(v -> v.getRegistrationNumber() + " (" + Math.round(weightUtilizationPct(v)) + "% weight)")
                            .limit(8)
                            .collect(Collectors.joining(", ")) + ".";
        } else {
            answer = "Average fleet weight utilization is " + Math.round(avgWeight * 10.0) / 10.0
                    + "% across " + activeFleet.size() + " operational vehicle(s) (" + lowUtil.size() + " under 25% load).";
        }

        return buildResponse(query, answer, "Vehicle payload & volume utilization telemetry",
                role, records.size(), records, followUps, false);
    }

    private NaturalLanguageQueryDtos.Response buildActiveRoutesResponse(
            String query,
            Role role,
            List<Route> routes,
            List<String> followUps
    ) {
        List<Route> active = routes.stream()
                .filter(r -> r.getStatus() == RouteStatus.ACTIVE)
                .collect(Collectors.toList());

        List<Map<String, Object>> records = active.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("name", r.getName());
            m.put("driverId", r.getDriverId());
            m.put("vehicleId", r.getVehicleId());
            m.put("stopsCount", r.getStops() != null ? r.getStops().size() : 0);
            m.put("distanceKm", r.getTotalDistanceKm());
            return m;
        }).collect(Collectors.toList());

        long plannedCount = routes.stream().filter(r -> r.getStatus() == RouteStatus.PLANNED).count();
        String answer = active.isEmpty()
                ? "There are currently 0 active routes running" + (plannedCount > 0 ? " (" + plannedCount + " planned route(s) queued)." : ".")
                : "There are currently " + active.size() + " active route(s) running: "
                        + active.stream().map(r -> r.getId() + " (" + r.getName() + ")").limit(8).collect(Collectors.joining(", ")) + ".";

        return buildResponse(query, answer, "Routes with status ACTIVE",
                role, active.size(), records, followUps, false);
    }

    private NaturalLanguageQueryDtos.Response buildIncompleteRoutesResponse(
            String query,
            Role role,
            List<Route> routes,
            List<Delivery> deliveries,
            List<Shipment> shipments,
            List<String> followUps
    ) {
        Map<String, List<Delivery>> deliveriesByRoute = deliveries.stream()
                .filter(d -> d.getRouteId() != null)
                .collect(Collectors.groupingBy(d -> d.getRouteId().toUpperCase()));
        Map<String, List<Shipment>> shipmentsByRoute = shipments.stream()
                .filter(s -> s.getRouteId() != null)
                .collect(Collectors.groupingBy(s -> s.getRouteId().toUpperCase()));

        List<Map<String, Object>> records = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        for (Route r : routes) {
            if (r.getStatus() == RouteStatus.COMPLETED || r.getStatus() == RouteStatus.CANCELLED) {
                continue;
            }
            long pendingStops = r.getStops() != null
                    ? r.getStops().stream().filter(st -> st.getStatus() == StopStatus.PENDING || st.getStatus() == StopStatus.ARRIVED).count()
                    : 0;
            long incompleteDeliveries = deliveriesByRoute.getOrDefault(r.getId().toUpperCase(), Collections.emptyList()).stream()
                    .filter(d -> d.getStatus() != DeliveryStatus.DELIVERED && d.getStatus() != DeliveryStatus.RETURNED)
                    .count();
            long incompleteShipments = shipmentsByRoute.getOrDefault(r.getId().toUpperCase(), Collections.emptyList()).stream()
                    .filter(s -> isPendingShipmentStatus(s.getStatus()) || s.getStatus() == ShipmentStatus.FAILED_DELIVERY)
                    .count();

            if (pendingStops > 0 || incompleteDeliveries > 0 || incompleteShipments > 0 || r.getStatus() == RouteStatus.ACTIVE) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("routeId", r.getId());
                m.put("name", r.getName());
                m.put("status", r.getStatus().name());
                m.put("driverId", r.getDriverId());
                m.put("pendingStops", pendingStops);
                m.put("incompleteDeliveries", Math.max(incompleteDeliveries, incompleteShipments));
                records.add(m);
                labels.add(r.getId() + " (" + r.getName() + ", pending stops: " + pendingStops + ")");
            }
        }

        String answer = records.isEmpty()
                ? "No routes with incomplete deliveries were found in the available records."
                : "Found " + records.size() + " route(s) with incomplete deliveries: "
                        + labels.stream().limit(8).collect(Collectors.joining(", ")) + ".";

        return buildResponse(query, answer, "Active/planned routes with pending stops or incomplete deliveries",
                role, records.size(), records, followUps, false);
    }

    private NaturalLanguageQueryDtos.Response buildRoutesNeedingAttentionResponse(
            String query,
            Role role,
            List<Route> routes,
            List<Shipment> shipments,
            List<Driver> drivers,
            List<Vehicle> vehicles,
            List<String> followUps
    ) {
        Map<String, Driver> driverMap = drivers.stream().collect(Collectors.toMap(d -> d.getId().toUpperCase(), d -> d, (a, b) -> a));
        Map<String, Vehicle> vehicleMap = vehicles.stream().collect(Collectors.toMap(v -> v.getId().toUpperCase(), v -> v, (a, b) -> a));
        Map<String, List<Shipment>> shipmentsByRoute = shipments.stream()
                .filter(s -> s.getRouteId() != null)
                .collect(Collectors.groupingBy(s -> s.getRouteId().toUpperCase()));

        LocalDate today = LocalDate.now();
        List<Map<String, Object>> records = new ArrayList<>();
        List<String> summaries = new ArrayList<>();

        for (Route r : routes) {
            if (r.getStatus() == RouteStatus.COMPLETED || r.getStatus() == RouteStatus.CANCELLED) {
                continue;
            }
            List<String> reasons = new ArrayList<>();
            if (r.getDriverId() == null || r.getDriverId().isBlank()) {
                reasons.add("No driver assigned");
            } else {
                Driver d = driverMap.get(r.getDriverId().toUpperCase());
                if (d != null && (d.getStatus() == DriverStatus.ON_LEAVE || d.getStatus() == DriverStatus.INACTIVE)) {
                    reasons.add("Assigned driver is " + d.getStatus());
                }
            }
            if (r.getVehicleId() == null || r.getVehicleId().isBlank()) {
                reasons.add("No vehicle assigned");
            } else {
                Vehicle v = vehicleMap.get(r.getVehicleId().toUpperCase());
                if (v != null && (v.getStatus() == VehicleStatus.UNDER_MAINTENANCE || v.getStatus() == VehicleStatus.INACTIVE)) {
                    reasons.add("Assigned vehicle is " + v.getStatus());
                }
            }
            if (r.getScheduledDate() != null && r.getScheduledDate().isBefore(today)) {
                reasons.add("Scheduled date " + r.getScheduledDate() + " has passed");
            }
            long distressedShipments = shipmentsByRoute.getOrDefault(r.getId().toUpperCase(), Collections.emptyList()).stream()
                    .filter(s -> s.getStatus() == ShipmentStatus.DELAYED || s.getStatus() == ShipmentStatus.FAILED_DELIVERY)
                    .count();
            if (distressedShipments > 0) {
                reasons.add(distressedShipments + " delayed/failed shipment(s)");
            }

            if (!reasons.isEmpty()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("routeId", r.getId());
                m.put("name", r.getName());
                m.put("status", r.getStatus().name());
                m.put("issues", String.join("; ", reasons));
                records.add(m);
                summaries.add(r.getId() + " (" + String.join(", ", reasons) + ")");
            }
        }

        String answer = records.isEmpty()
                ? "No routes currently require immediate operational attention."
                : "Found " + records.size() + " route(s) needing attention: "
                        + summaries.stream().limit(8).collect(Collectors.joining("; ")) + ".";

        return buildResponse(query, answer, "Routes with missing assignments, overdue schedules, or distressed shipments",
                role, records.size(), records, followUps, false);
    }

    // =========================================================================
    // DRIVER-SCOPED QUERY BUILDERS
    // =========================================================================
    private NaturalLanguageQueryDtos.Response buildDriverRoutesResponse(
            String query,
            Driver driver,
            List<Route> ownRoutes
    ) {
        List<Route> activeOrPlanned = ownRoutes.stream()
                .filter(r -> r.getStatus() != RouteStatus.CANCELLED)
                .collect(Collectors.toList());

        List<Map<String, Object>> records = activeOrPlanned.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("routeId", r.getId());
            m.put("name", r.getName());
            m.put("status", r.getStatus().name());
            m.put("scheduledDate", r.getScheduledDate() != null ? r.getScheduledDate().toString() : "N/A");
            m.put("stopsCount", r.getStops() != null ? r.getStops().size() : 0);
            m.put("distanceKm", r.getTotalDistanceKm());
            return m;
        }).collect(Collectors.toList());

        String answer = activeOrPlanned.isEmpty()
                ? "No routes are currently assigned to your driver profile (" + driver.getId() + ")."
                : "You (" + driver.getName() + ", " + driver.getId() + ") have " + activeOrPlanned.size()
                        + " assigned route(s): "
                        + activeOrPlanned.stream()
                        .map(r -> r.getId() + " - " + r.getName() + " [" + r.getStatus() + ", "
                                + (r.getStops() != null ? r.getStops().size() : 0) + " stops]")
                        .collect(Collectors.joining("; ")) + ".";

        return buildResponse(query, answer, "Routes assigned to driver " + driver.getId(),
                Role.DRIVER, activeOrPlanned.size(), records, DRIVER_FOLLOW_UPS, false);
    }

    private NaturalLanguageQueryDtos.Response buildDriverPendingShipmentsResponse(
            String query,
            Driver driver,
            List<Shipment> ownShipments
    ) {
        List<Shipment> pending = ownShipments.stream()
                .filter(s -> isPendingShipmentStatus(s.getStatus()))
                .collect(Collectors.toList());

        List<Map<String, Object>> records = pending.stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("shipmentId", s.getId());
            m.put("customer", s.getCustomerName());
            m.put("deliveryAddress", s.getDeliveryAddress());
            m.put("priority", s.getPriority() != null ? s.getPriority().name() : "");
            m.put("status", s.getStatus().name());
            return m;
        }).collect(Collectors.toList());

        String answer = pending.isEmpty()
                ? "You currently have 0 pending shipments assigned to you."
                : "You have " + pending.size() + " pending shipment(s) assigned: "
                        + pending.stream()
                        .map(s -> s.getId() + " for " + s.getCustomerName() + " (" + s.getStatus().name() + ")")
                        .limit(8)
                        .collect(Collectors.joining(", ")) + ".";

        return buildResponse(query, answer, "Pending shipments assigned to driver " + driver.getId(),
                Role.DRIVER, pending.size(), records, DRIVER_FOLLOW_UPS, false);
    }

    private NaturalLanguageQueryDtos.Response buildDriverNextDeliveryResponse(
            String query,
            Driver driver,
            List<Route> ownRoutes,
            List<Shipment> ownShipments,
            List<Delivery> ownDeliveries
    ) {
        Route currentRoute = ownRoutes.stream()
                .filter(r -> r.getStatus() == RouteStatus.ACTIVE)
                .findFirst()
                .orElse(ownRoutes.stream().filter(r -> r.getStatus() == RouteStatus.PLANNED).findFirst().orElse(null));

        if (currentRoute != null && currentRoute.getStops() != null) {
            Optional<RouteStop> nextStopOpt = currentRoute.getStops().stream()
                    .filter(st -> st.getStatus() == StopStatus.ARRIVED || st.getStatus() == StopStatus.PENDING)
                    .sorted(Comparator.comparingInt(RouteStop::getSequence))
                    .findFirst();
            if (nextStopOpt.isPresent()) {
                RouteStop stop = nextStopOpt.get();
                Map<String, Object> rec = new LinkedHashMap<>();
                rec.put("routeId", currentRoute.getId());
                rec.put("sequence", stop.getSequence());
                rec.put("shipmentId", stop.getShipmentId());
                rec.put("address", stop.getAddress());
                rec.put("city", stop.getCity());
                rec.put("status", stop.getStatus().name());
                rec.put("estimatedArrival", stop.getEstimatedArrival());

                String answer = "Your next scheduled stop on route " + currentRoute.getId() + " (" + currentRoute.getName()
                        + ") is Stop #" + stop.getSequence()
                        + (stop.getShipmentId() != null ? " for shipment " + stop.getShipmentId() : "")
                        + " at " + (stop.getAddress() != null ? stop.getAddress() : "assigned destination")
                        + (stop.getEstimatedArrival() != null && !stop.getEstimatedArrival().isBlank()
                        ? " (ETA: " + stop.getEstimatedArrival() + ")" : "") + ".";

                return buildResponse(query, answer, "Next stop on driver's active/planned route",
                        Role.DRIVER, 1, List.of(rec), DRIVER_FOLLOW_UPS, false);
            }
        }

        Optional<Delivery> nextDeliv = ownDeliveries.stream()
                .filter(d -> d.getStatus() == DeliveryStatus.OUT_FOR_DELIVERY
                        || d.getStatus() == DeliveryStatus.IN_TRANSIT
                        || d.getStatus() == DeliveryStatus.SCHEDULED)
                .findFirst();

        if (nextDeliv.isPresent()) {
            Delivery d = nextDeliv.get();
            Map<String, Object> rec = new LinkedHashMap<>();
            rec.put("deliveryId", d.getId());
            rec.put("shipmentId", d.getShipmentId());
            rec.put("address", d.getDestinationAddress());
            rec.put("city", d.getDestinationCity());
            rec.put("status", d.getStatus().name());
            String answer = "Your next delivery is " + d.getId() + " (Shipment " + d.getShipmentId()
                    + ") to " + d.getDestinationAddress() + " (currently " + d.getStatus().name() + ").";
            return buildResponse(query, answer, "Next pending delivery for driver " + driver.getId(),
                    Role.DRIVER, 1, List.of(rec), DRIVER_FOLLOW_UPS, false);
        }

        Optional<Shipment> nextShip = ownShipments.stream()
                .filter(s -> isPendingShipmentStatus(s.getStatus()))
                .findFirst();

        if (nextShip.isPresent()) {
            Shipment s = nextShip.get();
            Map<String, Object> rec = new LinkedHashMap<>();
            rec.put("shipmentId", s.getId());
            rec.put("customer", s.getCustomerName());
            rec.put("address", s.getDeliveryAddress());
            rec.put("status", s.getStatus().name());
            String answer = "Your next pending shipment is " + s.getId() + " for " + s.getCustomerName()
                    + " at " + s.getDeliveryAddress() + " (status: " + s.getStatus().name() + ").";
            return buildResponse(query, answer, "Next pending shipment for driver " + driver.getId(),
                    Role.DRIVER, 1, List.of(rec), DRIVER_FOLLOW_UPS, false);
        }

        return buildResponse(query,
                "You have no remaining deliveries or route stops to complete right now.",
                "Driver delivery queue (" + driver.getId() + ")",
                Role.DRIVER, 0, Collections.emptyList(), DRIVER_FOLLOW_UPS, false);
    }

    private NaturalLanguageQueryDtos.Response buildDriverFailedResponse(
            String query,
            Driver driver,
            List<Shipment> ownShipments,
            List<Delivery> ownDeliveries
    ) {
        List<Map<String, Object>> records = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (Delivery d : ownDeliveries) {
            if (d.getStatus() == DeliveryStatus.FAILED || d.getStatus() == DeliveryStatus.RETURNED) {
                if (d.getShipmentId() != null) seen.add(d.getShipmentId().toUpperCase());
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("deliveryId", d.getId());
                m.put("shipmentId", d.getShipmentId());
                m.put("address", d.getDestinationAddress());
                m.put("status", d.getStatus().name());
                m.put("failureReason", d.getFailureReason());
                records.add(m);
            }
        }
        for (Shipment s : ownShipments) {
            if (s.getStatus() == ShipmentStatus.FAILED_DELIVERY
                    && (s.getId() == null || !seen.contains(s.getId().toUpperCase()))) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("shipmentId", s.getId());
                m.put("customer", s.getCustomerName());
                m.put("address", s.getDeliveryAddress());
                m.put("status", s.getStatus().name());
                records.add(m);
            }
        }

        String answer = records.isEmpty()
                ? "None of your assigned shipments have failed delivery attempts in the available records."
                : "You have " + records.size() + " assigned delivery/shipment record(s) with failed attempts.";

        return buildResponse(query, answer, "Failed deliveries assigned to driver " + driver.getId(),
                Role.DRIVER, records.size(), records, DRIVER_FOLLOW_UPS, false);
    }

    private NaturalLanguageQueryDtos.Response buildDriverDeliveryStatusResponse(
            String query,
            Driver driver,
            List<Delivery> ownDeliveries,
            List<Shipment> ownShipments
    ) {
        if (ownDeliveries.isEmpty() && ownShipments.isEmpty()) {
            return buildResponse(query,
                    "You currently have no assigned deliveries in the available records.",
                    "Driver deliveries (" + driver.getId() + ")",
                    Role.DRIVER, 0, Collections.emptyList(), DRIVER_FOLLOW_UPS, false);
        }

        if (!ownDeliveries.isEmpty()) {
            Map<DeliveryStatus, Long> counts = ownDeliveries.stream()
                    .filter(d -> d.getStatus() != null)
                    .collect(Collectors.groupingBy(Delivery::getStatus, LinkedHashMap::new, Collectors.counting()));
            List<Map<String, Object>> records = ownDeliveries.stream().map(d -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("deliveryId", d.getId());
                m.put("shipmentId", d.getShipmentId());
                m.put("destination", d.getDestinationAddress());
                m.put("status", d.getStatus().name());
                return m;
            }).collect(Collectors.toList());

            String summary = counts.entrySet().stream()
                    .map(e -> e.getKey().name() + ": " + e.getValue())
                    .collect(Collectors.joining(", "));
            String answer = "You have " + ownDeliveries.size() + " assigned delivery record(s): " + summary + ".";
            return buildResponse(query, answer, "Delivery progress for driver " + driver.getId(),
                    Role.DRIVER, ownDeliveries.size(), records, DRIVER_FOLLOW_UPS, false);
        }

        Map<ShipmentStatus, Long> counts = ownShipments.stream()
                .filter(s -> s.getStatus() != null)
                .collect(Collectors.groupingBy(Shipment::getStatus, LinkedHashMap::new, Collectors.counting()));
        List<Map<String, Object>> records = ownShipments.stream().map(s -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("shipmentId", s.getId());
            m.put("customer", s.getCustomerName());
            m.put("status", s.getStatus().name());
            return m;
        }).collect(Collectors.toList());
        String summary = counts.entrySet().stream()
                .map(e -> e.getKey().name() + ": " + e.getValue())
                .collect(Collectors.joining(", "));
        return buildResponse(query,
                "You have " + ownShipments.size() + " assigned shipment(s): " + summary + ".",
                "Assigned shipment progress for driver " + driver.getId(),
                Role.DRIVER, ownShipments.size(), records, DRIVER_FOLLOW_UPS, false);
    }

    private NaturalLanguageQueryDtos.Response buildDriverNotificationsResponse(
            String query,
            Driver driver,
            List<Notification> ownNotifications
    ) {
        if (ownNotifications.isEmpty()) {
            return buildResponse(query,
                    "You currently have no delivery notifications.",
                    "Notifications for driver " + driver.getId(),
                    Role.DRIVER, 0, Collections.emptyList(), DRIVER_FOLLOW_UPS, false);
        }

        long unread = ownNotifications.stream().filter(n -> !n.isRead()).count();
        List<Map<String, Object>> records = ownNotifications.stream().limit(10).map(n -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", n.getId());
            m.put("type", n.getType() != null ? n.getType().name() : "");
            m.put("title", n.getTitle());
            m.put("message", n.getMessage());
            m.put("read", n.isRead());
            return m;
        }).collect(Collectors.toList());

        String answer = "You have " + ownNotifications.size() + " notification(s) (" + unread + " unread): "
                + ownNotifications.stream().limit(3).map(Notification::getTitle).collect(Collectors.joining("; ")) + ".";

        return buildResponse(query, answer, "Notifications for driver " + driver.getId(),
                Role.DRIVER, ownNotifications.size(), records, DRIVER_FOLLOW_UPS, false);
    }

    private NaturalLanguageQueryDtos.Response buildDriverVehicleResponse(
            String query,
            Driver driver,
            List<Route> ownRoutes
    ) {
        String vehicleId = driver.getVehicleId();
        if ((vehicleId == null || vehicleId.isBlank())) {
            vehicleId = ownRoutes.stream()
                    .filter(r -> r.getVehicleId() != null && !r.getVehicleId().isBlank())
                    .map(Route::getVehicleId)
                    .findFirst()
                    .orElse(null);
        }

        Vehicle vehicle = vehicleId != null ? vehicleRepository.findById(vehicleId).orElse(null) : null;
        if (vehicle == null) {
            return buildResponse(query,
                    "No vehicle is currently assigned to your driver profile (" + driver.getId() + ").",
                    "Assigned vehicle for driver " + driver.getId(),
                    Role.DRIVER, 0, Collections.emptyList(), DRIVER_FOLLOW_UPS, false);
        }

        Map<String, Object> rec = new LinkedHashMap<>();
        rec.put("vehicleId", vehicle.getId());
        rec.put("registration", vehicle.getRegistrationNumber());
        rec.put("model", joinNonBlank(vehicle.getManufacturer(), vehicle.getModel()));
        rec.put("type", vehicle.getType() != null ? vehicle.getType().name() : "");
        rec.put("currentWeightKg", vehicle.getCurrentWeightKg());
        rec.put("maxWeightKg", vehicle.getMaxWeightKg());

        String answer = "Your assigned vehicle is " + vehicle.getRegistrationNumber() + " ("
                + joinNonBlank(vehicle.getManufacturer(), vehicle.getModel()) + ", "
                + vehicle.getCurrentWeightKg() + " / " + vehicle.getMaxWeightKg() + " kg loaded).";

        return buildResponse(query, answer, "Assigned vehicle for driver " + driver.getId(),
                Role.DRIVER, 1, List.of(rec), DRIVER_FOLLOW_UPS, false);
    }

    // =========================================================================
    // LLM & RESPONSE HELPERS
    // =========================================================================
    private NaturalLanguageQueryDtos.Response buildGeneralOrLlmResponse(
            String query,
            List<NaturalLanguageQueryDtos.ConversationTurn> history,
            Role role,
            String dataContext,
            String contextSummary,
            String fallbackAnswer,
            String systemInstruction,
            List<String> followUps
    ) {
        if (aiClient.isAvailable()) {
            StringBuilder promptBuilder = new StringBuilder();
            if (history != null && !history.isEmpty()) {
                promptBuilder.append("Recent conversation:\n");
                history.stream()
                        .skip(Math.max(0, history.size() - 4))
                        .forEach(t -> promptBuilder.append(t.getRole()).append(": ").append(t.getContent()).append("\n"));
                promptBuilder.append("\n");
            }
            promptBuilder.append("Current question: ").append(query)
                    .append("\nAuthorized database context: ").append(contextSummary);

            Optional<String> aiRes = aiClient.promptStrict(systemInstruction, promptBuilder.toString());
            if (aiRes.isPresent() && !aiRes.get().isBlank()) {
                return buildResponse(query, aiRes.get().trim(),
                        dataContext + " (AI synthesized via " + aiClient.getModelName() + ")",
                        role, 0, Collections.emptyList(), followUps, true);
            }
        }

        return buildResponse(query, fallbackAnswer, dataContext, role, 0, Collections.emptyList(), followUps, false);
    }

    private NaturalLanguageQueryDtos.Response emptyQueryResponse(String query, Role role, List<String> followUps) {
        return NaturalLanguageQueryDtos.Response.builder()
                .originalQuery(query)
                .answer("Please enter an operational question to query FleetOps data.")
                .dataContext("Empty query")
                .authorizedRole(role.name())
                .supportingRecordsCount(0)
                .supportedByData(false)
                .supportingData(Collections.emptyList())
                .suggestedFollowUps(followUps)
                .metadata(buildMetadata(false))
                .build();
    }

    private NaturalLanguageQueryDtos.Response buildResponse(
            String query,
            String answer,
            String dataContext,
            Role role,
            int supportingCount,
            List<Map<String, Object>> supportingData,
            List<String> followUps,
            boolean aiUsed
    ) {
        return NaturalLanguageQueryDtos.Response.builder()
                .originalQuery(query)
                .answer(answer)
                .dataContext(dataContext)
                .authorizedRole(role.name())
                .supportingRecordsCount(supportingCount)
                .supportedByData(true)
                .supportingData(supportingData)
                .suggestedFollowUps(followUps)
                .metadata(buildMetadata(aiUsed))
                .build();
    }

    private AiMetadata buildMetadata(boolean aiUsed) {
        return AiMetadata.builder()
                .provider(aiUsed ? aiClient.getProviderName() : "FleetOps Query Engine")
                .model(aiUsed ? aiClient.getModelName() : "nl-query-engine-v2")
                .executionMode(aiUsed ? "EXTERNAL_LLM" : "DETERMINISTIC_ENGINE")
                .dataBasis("Live FleetOps operational database tables with role-scoped authorization")
                .prototypeEstimate(false)
                .generatedAt(LocalDateTime.now())
                .build();
    }

    // =========================================================================
    // INTENT MATCHERS & FORMATTING UTILITIES
    // =========================================================================
    private boolean isFailedDeliveryIntent(String lower) {
        return lower.contains("failed") || lower.contains("fail") || lower.contains("undelivered");
    }

    private boolean isUnavailableVehicleIntent(String lower) {
        return (lower.contains("vehicle") || lower.contains("truck") || lower.contains("van") || lower.contains("fleet"))
                && (lower.contains("unavailable") || lower.contains("maintenance") || lower.contains("offline")
                || lower.contains("inactive") || lower.contains("grounded"));
    }

    private boolean isAvailableVehicleIntent(String lower) {
        return !lower.contains("unavailable")
                && (lower.contains("vehicle") || lower.contains("truck") || lower.contains("van"))
                && (lower.contains("available") || lower.contains("free") || lower.contains("ready"));
    }

    private boolean isLowUtilizationIntent(String lower) {
        return lower.contains("utilization") || lower.contains("underutilized") || lower.contains("under-utilized")
                || lower.contains("capacity") || lower.contains("load");
    }

    private boolean isMonthlyDeliveredIntent(String lower) {
        return lower.contains("delivered") && (lower.contains("month") || lower.contains("how many"));
    }

    private boolean isActiveRoutesIntent(String lower) {
        return (lower.contains("route") || lower.contains("routes"))
                && (lower.contains("active") || lower.contains("running") || lower.contains("how many"));
    }

    private boolean isIncompleteRoutesIntent(String lower) {
        return (lower.contains("route") || lower.contains("routes"))
                && (lower.contains("incomplete") || lower.contains("unfinished") || lower.contains("pending"));
    }

    private boolean isRoutesAttentionIntent(String lower) {
        return (lower.contains("route") || lower.contains("routes"))
                && (lower.contains("attention") || lower.contains("issue") || lower.contains("problem") || lower.contains("stalled"));
    }

    private boolean isDelayedShipmentIntent(String lower) {
        return lower.contains("delayed") || lower.contains("delay") || lower.contains("overdue") || lower.contains("late");
    }

    private boolean isAttentionShipmentIntent(String lower) {
        return lower.contains("attention") || lower.contains("urgent") || lower.contains("priority");
    }

    private boolean isAvailableDriversIntent(String lower) {
        return lower.contains("driver") && (lower.contains("available") || lower.contains("assignment") || lower.contains("how many") || lower.contains("ready"));
    }

    private boolean isDriverRoutesIntent(String lower) {
        return lower.contains("route") || lower.contains("routes");
    }

    private boolean isDriverPendingShipmentsIntent(String lower) {
        return lower.contains("pending") || (lower.contains("shipment") && !lower.contains("fail"));
    }

    private boolean isDriverNextDeliveryIntent(String lower) {
        return lower.contains("next") || lower.contains("complete next") || lower.contains("first stop");
    }

    private boolean isDriverFailedIntent(String lower) {
        return lower.contains("fail") || lower.contains("failed") || lower.contains("exception");
    }

    private boolean isDriverDeliveryStatusIntent(String lower) {
        return lower.contains("deliver") || lower.contains("status") || lower.contains("progress");
    }

    private boolean isDriverNotificationsIntent(String lower) {
        return lower.contains("notification") || lower.contains("alert") || lower.contains("message");
    }

    private boolean isPendingShipmentStatus(ShipmentStatus status) {
        return status == ShipmentStatus.PENDING
                || status == ShipmentStatus.SCHEDULED
                || status == ShipmentStatus.ASSIGNED
                || status == ShipmentStatus.IN_TRANSIT
                || status == ShipmentStatus.OUT_FOR_DELIVERY
                || status == ShipmentStatus.DELAYED;
    }

    private double weightUtilizationPct(Vehicle v) {
        return v.getMaxWeightKg() > 0 ? (v.getCurrentWeightKg() / v.getMaxWeightKg()) * 100.0 : 0.0;
    }

    private double volumeUtilizationPct(Vehicle v) {
        return v.getMaxVolumeM3() > 0 ? (v.getCurrentVolumeM3() / v.getMaxVolumeM3()) * 100.0 : 0.0;
    }

    private String resolveArea(String explicitCity, String stopCity, String address) {
        if (explicitCity != null && !explicitCity.isBlank()) {
            return explicitCity.trim();
        }
        if (stopCity != null && !stopCity.isBlank()) {
            return stopCity.trim();
        }
        if (address != null && !address.isBlank()) {
            String[] parts = address.split(",");
            for (int i = parts.length - 1; i >= 0; i--) {
                String candidate = parts[i].replaceAll("\\b\\d{5,6}\\b", "").replaceAll("[-]+$", "").trim();
                if (!candidate.isBlank() && candidate.length() >= 2) {
                    return candidate;
                }
            }
            return address.trim();
        }
        return "Unspecified Area";
    }

    private String buildFleetSummaryContext(
            List<Shipment> shipments,
            List<Vehicle> vehicles,
            List<Driver> drivers,
            List<Route> routes,
            List<Delivery> deliveries
    ) {
        return "Total Shipments=" + shipments.size()
                + ", Delivered Shipments=" + shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELIVERED).count()
                + ", Delayed Shipments=" + shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.DELAYED).count()
                + ", Failed Shipments=" + shipments.stream().filter(s -> s.getStatus() == ShipmentStatus.FAILED_DELIVERY).count()
                + ", Total Vehicles=" + vehicles.size()
                + " (Available=" + vehicles.stream().filter(v -> v.getStatus() == VehicleStatus.AVAILABLE).count()
                + ", Maintenance/Inactive=" + vehicles.stream().filter(v -> v.getStatus() == VehicleStatus.UNDER_MAINTENANCE || v.getStatus() == VehicleStatus.INACTIVE).count() + ")"
                + ", Total Drivers=" + drivers.size()
                + " (Available=" + drivers.stream().filter(d -> d.getStatus() == DriverStatus.AVAILABLE).count() + ")"
                + ", Active Routes=" + routes.stream().filter(r -> r.getStatus() == RouteStatus.ACTIVE).count()
                + ", Total Deliveries=" + deliveries.size();
    }

    private String normalizeQuery(NaturalLanguageQueryDtos.Request request) {
        return request != null && request.getQuery() != null ? request.getQuery().trim() : "";
    }

    private boolean containsAny(String text, String... phrases) {
        for (String p : phrases) {
            if (text.contains(p)) return true;
        }
        return false;
    }

    private String joinNonBlank(String a, String b) {
        String s1 = a != null ? a.trim() : "";
        String s2 = b != null ? b.trim() : "";
        if (!s1.isEmpty() && !s2.isEmpty()) return s1 + " " + s2;
        return !s1.isEmpty() ? s1 : s2;
    }

    private <T> List<T> safeList(List<T> list) {
        return list != null ? list : Collections.emptyList();
    }
}
