package com.fleetops.model;

import jakarta.persistence.*;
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
@Entity
@Table(name = "drivers")
public class Driver {
    @Id
    private String id; // DR-001
    private String name;
    private String email;
    private String phone;
    private String address;
    private String city;
    @Column(name="license_number")
    private String licenseNumber;
    @Column(name="license_expiry")
    private LocalDate licenseExpiry;
    @Column(name="experience_years")
    private int experienceYears;
    @Enumerated(EnumType.STRING)
    private DriverStatus status; // AVAILABLE, ASSIGNED, ON_DELIVERY, ON_LEAVE, INACTIVE
    @Column(name="vehicle_id")
    private String vehicleId;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "driver_shipments", joinColumns = @JoinColumn(name = "driver_id"))
    @Column(name = "shipment_id")
    @Builder.Default
    private List<String> currentShipmentIds = new ArrayList<>();

    @Column(name="created_at")
    private LocalDateTime createdAt;
    @Column(name="user_id")
    private String userId;
    @Column(name="performance_rating")
    private double performanceRating;
    @Column(name="total_deliveries")
    private int totalDeliveries;
    @Column(name="successful_deliveries")
    private int successfulDeliveries;
}
