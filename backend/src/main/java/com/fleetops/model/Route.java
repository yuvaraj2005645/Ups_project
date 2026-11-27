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
@Table(name = "routes")
public class Route {
    @Id
    private String id; // RT-001
    private String name;
    @Column(name="warehouse_id")
    private String warehouseId;
    @Column(name="origin_name")
    private String originName;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "route_id", nullable = false)
    @OrderBy("sequence ASC")
    @Builder.Default
    private List<RouteStop> stops = new ArrayList<>();

    @Column(name="total_distance_km")
    private double totalDistanceKm;
    @Column(name="estimated_duration_min")
    private int estimatedDurationMin;
    @Enumerated(EnumType.STRING)
    private RouteStatus status;
    @Column(name="driver_id")
    private String driverId;
    @Column(name="vehicle_id")
    private String vehicleId;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "route_shipments", joinColumns = @JoinColumn(name = "route_id"))
    @Column(name = "shipment_id")
    @Builder.Default
    private List<String> shipmentIds = new ArrayList<>();

    @Column(name="scheduled_date")
    private LocalDate scheduledDate;
    @Column(name="created_at")
    private LocalDateTime createdAt;
    private boolean optimized;
    @Column(name="original_distance_km")
    private double originalDistanceKm;
}
