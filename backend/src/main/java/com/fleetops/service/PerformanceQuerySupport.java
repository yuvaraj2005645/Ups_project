package com.fleetops.service;

import com.fleetops.model.*;
import jakarta.annotation.PreDestroy;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;

/**
 * High-performance read-only query support that avoids fetching multi-megabyte
 * base64 LOB columns or triggering Hibernate @ElementCollection/@OneToMany N+1 loops
 * on list, dashboard, AI analytics, and reporting endpoints.
 */
@Slf4j
@Component
public class PerformanceQuerySupport {

    private final EntityManagerFactory emf;
    private final ExecutorService queryExecutor;

    public PerformanceQuerySupport(EntityManagerFactory emf) {
        this.emf = emf;
        this.queryExecutor = Executors.newFixedThreadPool(8, r -> {
            Thread t = new Thread(r);
            t.setName("fleetops-perf-query-" + t.threadId());
            t.setDaemon(true);
            return t;
        });
    }

    @PreDestroy
    public void shutdown() {
        queryExecutor.shutdownNow();
    }

    public <T> CompletableFuture<T> supplyAsync(Supplier<T> task) {
        return CompletableFuture.supplyAsync(task, queryExecutor);
    }

    public List<Driver> findAllDriverSummaries(boolean includeCurrentShipments) {
        return withEntityManager(em -> {
            List<Object[]> rows = em.createQuery(
                    "SELECT d.id, d.name, d.email, d.phone, d.address, d.city, " +
                    "d.licenseNumber, d.licenseType, d.licenseExpiry, d.experienceYears, " +
                    "d.emergencyContact, d.verificationStatus, d.rejectionReason, " +
                    "d.verifiedBy, d.verifiedAt, d.licenseDocumentName, d.licenseDocumentType, " +
                    "d.status, d.vehicleId, d.createdAt, d.userId, d.performanceRating, " +
                    "d.totalDeliveries, d.successfulDeliveries, d.version " +
                    "FROM Driver d",
                    Object[].class
            ).getResultList();

            Map<String, List<String>> shipmentsByDriver = includeCurrentShipments
                    ? loadDriverShipmentIdsMap(em)
                    : Collections.emptyMap();

            List<Driver> result = new ArrayList<>(rows.size());
            for (Object[] r : rows) {
                String id = (String) r[0];
                List<String> assigned = includeCurrentShipments
                        ? new ArrayList<>(shipmentsByDriver.getOrDefault(id, Collections.emptyList()))
                        : new ArrayList<>();
                result.add(Driver.builder()
                        .id(id)
                        .name((String) r[1])
                        .email((String) r[2])
                        .phone((String) r[3])
                        .address((String) r[4])
                        .city((String) r[5])
                        .licenseNumber((String) r[6])
                        .licenseType((String) r[7])
                        .licenseExpiry((LocalDate) r[8])
                        .experienceYears(r[9] != null ? ((Number) r[9]).intValue() : 0)
                        .emergencyContact((String) r[10])
                        .verificationStatus((DriverVerificationStatus) r[11])
                        .rejectionReason((String) r[12])
                        .verifiedBy((String) r[13])
                        .verifiedAt((LocalDateTime) r[14])
                        .licenseDocumentName((String) r[15])
                        .licenseDocumentType((String) r[16])
                        .status((DriverStatus) r[17])
                        .vehicleId((String) r[18])
                        .createdAt((LocalDateTime) r[19])
                        .userId((String) r[20])
                        .performanceRating(r[21] != null ? ((Number) r[21]).doubleValue() : 0.0)
                        .totalDeliveries(r[22] != null ? ((Number) r[22]).intValue() : 0)
                        .successfulDeliveries(r[23] != null ? ((Number) r[23]).intValue() : 0)
                        .version(r[24] != null ? ((Number) r[24]).longValue() : 0L)
                        .currentShipmentIds(assigned)
                        .build());
            }
            return result;
        });
    }

    @SuppressWarnings("unchecked")
    private Map<String, List<String>> loadDriverShipmentIdsMap(EntityManager em) {
        List<Object[]> pairs = em.createNativeQuery(
                "SELECT driver_id, shipment_id FROM driver_shipments"
        ).getResultList();
        Map<String, List<String>> map = new HashMap<>();
        for (Object[] pair : pairs) {
            if (pair[0] != null && pair[1] != null) {
                map.computeIfAbsent(pair[0].toString(), k -> new ArrayList<>())
                        .add(pair[1].toString());
            }
        }
        return map;
    }

    public List<Delivery> findAllDeliverySummaries() {
        return withEntityManager(em -> {
            List<Object[]> rows = em.createQuery(
                    "SELECT d.id, d.shipmentId, d.driverId, d.vehicleId, d.routeId, " +
                    "d.destinationAddress, d.destinationCity, d.scheduledDate, d.deliveryDate, " +
                    "d.status, d.receiverName, d.receiverPhone, d.receiverRelationship, d.remarks, " +
                    "d.createdAt, d.failureReason, d.gpsLat, d.gpsLng, d.customerRating, " +
                    "d.customerFeedback, d.customerFeedbackRemarks, d.version " +
                    "FROM Delivery d",
                    Object[].class
            ).getResultList();

            List<Delivery> result = new ArrayList<>(rows.size());
            for (Object[] r : rows) {
                result.add(Delivery.builder()
                        .id((String) r[0])
                        .shipmentId((String) r[1])
                        .driverId((String) r[2])
                        .vehicleId((String) r[3])
                        .routeId((String) r[4])
                        .destinationAddress((String) r[5])
                        .destinationCity((String) r[6])
                        .scheduledDate((LocalDate) r[7])
                        .deliveryDate((LocalDateTime) r[8])
                        .status((DeliveryStatus) r[9])
                        .receiverName((String) r[10])
                        .receiverPhone((String) r[11])
                        .receiverRelationship((String) r[12])
                        .remarks((String) r[13])
                        .createdAt((LocalDateTime) r[14])
                        .failureReason((String) r[15])
                        .gpsLat((Double) r[16])
                        .gpsLng((Double) r[17])
                        .customerRating((Integer) r[18])
                        .customerFeedback((String) r[19])
                        .customerFeedbackRemarks((String) r[20])
                        .version(r[21] != null ? ((Number) r[21]).longValue() : 0L)
                        .build());
            }
            return result;
        });
    }

    public List<Route> findAllRoutesWithStops() {
        return withEntityManager(em -> em.createQuery(
                "SELECT DISTINCT r FROM Route r LEFT JOIN FETCH r.stops",
                Route.class
        ).getResultList());
    }

    public List<Route> findRouteDistanceSummaries() {
        return withEntityManager(em -> {
            List<Object[]> rows = em.createQuery(
                    "SELECT r.id, r.name, r.totalDistanceKm, r.originalDistanceKm, r.status FROM Route r",
                    Object[].class
            ).getResultList();
            List<Route> result = new ArrayList<>(rows.size());
            for (Object[] r : rows) {
                result.add(Route.builder()
                        .id((String) r[0])
                        .name((String) r[1])
                        .totalDistanceKm(r[2] != null ? ((Number) r[2]).doubleValue() : 0.0)
                        .originalDistanceKm(r[3] != null ? ((Number) r[3]).doubleValue() : 0.0)
                        .status((RouteStatus) r[4])
                        .build());
            }
            return result;
        });
    }

    public List<Shipment> findShipmentsByStatus(ShipmentStatus status) {
        return withEntityManager(em -> em.createQuery(
                "SELECT s FROM Shipment s WHERE s.status = :status",
                Shipment.class
        ).setParameter("status", status).getResultList());
    }

    public <T> T withEntityManager(java.util.function.Function<EntityManager, T> work) {
        EntityManager em = emf.createEntityManager();
        try {
            return work.apply(em);
        } finally {
            em.close();
        }
    }
}
