package com.fleetops.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "vehicles")
public class Vehicle {
    @Id
    private String id; // VH-001
    @Column(name="registration_number")
    private String registrationNumber; // TN23AB1234
    private String manufacturer;
    private String model;
    @Enumerated(EnumType.STRING)
    @Column(name = "type")
    private VehicleType type; // MINI_TRUCK, DELIVERY_VAN, PICKUP_TRUCK, HEAVY_TRUCK, CONTAINER_TRUCK
    @Column(name="max_weight_kg")
    private double maxWeightKg;
    @Column(name="max_volume_m3")
    private double maxVolumeM3;
    @Column(name="current_weight_kg")
    private double currentWeightKg;
    @Column(name="current_volume_m3")
    private double currentVolumeM3;
    @Enumerated(EnumType.STRING)
    @Column(name = "fuel_type")
    private FuelType fuelType; // DIESEL, PETROL, CNG, ELECTRIC
    @Column(name="fuel_tank_capacity_l")
    private double fuelTankCapacityL;
    @Enumerated(EnumType.STRING)
    private VehicleStatus status; // AVAILABLE, ASSIGNED, IN_TRANSIT, UNDER_MAINTENANCE, INACTIVE
    @Column(name="driver_id")
    private String driverId;
    @Column(name="maintenance_due")
    private String maintenanceDue;
    @Column(name="last_maintenance")
    private String lastMaintenance;
    private int year;
    private String color;

    @Version
    @Builder.Default
    private Long version = 0L;
}
