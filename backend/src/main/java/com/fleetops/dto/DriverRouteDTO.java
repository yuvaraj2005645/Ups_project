package com.fleetops.dto;

import com.fleetops.model.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DriverRouteDTO {
    private String id;
    private String name;
    private String warehouseId;
    private String originName;
    private String originAddress;
    private double originLat;
    private double originLng;
    private String destinationAddress;
    private double destinationLat;
    private double destinationLng;
    private double totalDistanceKm;
    private double originalDistanceKm;
    private int estimatedDurationMin;
    private RouteStatus status;
    private String driverId;
    private String vehicleId;
    private LocalDate scheduledDate;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private boolean optimized;

    @Builder.Default
    private List<RouteStop> stops = new ArrayList<>();

    @Builder.Default
    private List<String> shipmentIds = new ArrayList<>();

    private VehicleSummary vehicle;
    private DriverSummary driver;

    @Builder.Default
    private List<ShipmentSummary> shipments = new ArrayList<>();

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class VehicleSummary {
        private String id;
        private String registrationNumber;
        private String manufacturer;
        private String model;
        private VehicleType type;
        private VehicleStatus status;
        private double currentWeightKg;
        private double maxWeightKg;
        private double currentVolumeM3;
        private double maxVolumeM3;
        private FuelType fuelType;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DriverSummary {
        private String id;
        private String name;
        private String phone;
        private DriverStatus status;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ShipmentSummary {
        private String id;
        private String customerId;
        private String customerName;
        private String customerPhone;
        private String pickupAddress;
        private String deliveryAddress;
        private double weightKg;
        private double volumeM3;
        private ShipmentPriority priority;
        private ShipmentStatus status;
        private LocalDate expectedDeliveryDate;
        private String notes;
        private String deliveryId;
        private DeliveryStatus deliveryStatus;
    }
}
