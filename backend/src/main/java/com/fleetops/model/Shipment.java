package com.fleetops.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "shipments")
public class Shipment {
    @Id
    private String id; // SH-1001
    @Column(name="customer_id")
    private String customerId;
    @Column(name="customer_name")
    private String customerName;
    @Column(name="pickup_address")
    private String pickupAddress;
    @Column(name="pickup_lat")
    private double pickupLat;
    @Column(name="pickup_lng")
    private double pickupLng;
    @Column(name="delivery_address")
    private String deliveryAddress;
    @Column(name="delivery_lat")
    private double deliveryLat;
    @Column(name="delivery_lng")
    private double deliveryLng;
    @Column(name="package_description")
    private String packageDescription;
    @Column(name="weight_kg")
    private double weightKg;
    @Column(name="volume_m3")
    private double volumeM3;
    private int quantity;
    @Enumerated(EnumType.STRING)
    private ShipmentPriority priority;
    @Enumerated(EnumType.STRING)
    private ShipmentStatus status;
    @Column(name="expected_delivery_date")
    private LocalDate expectedDeliveryDate;
    @Column(name="driver_id")
    private String driverId;
    @Column(name="vehicle_id")
    private String vehicleId;
    @Column(name="route_id")
    private String routeId;
    @Column(name="warehouse_id")
    private String warehouseId;
    @Column(name="created_at")
    private LocalDateTime createdAt;
    @Column(name="updated_at")
    private LocalDateTime updatedAt;
    private String createdBy;
    private String notes;

    @Version
    @Builder.Default
    private Long version = 0L;
}
