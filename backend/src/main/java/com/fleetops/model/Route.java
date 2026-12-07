package com.fleetops.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;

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
    @Column(name = "warehouse_id")
    private String warehouseId;
    @Column(name = "origin_name")
    private String originName;
    @Column(name = "origin_address")
    private String originAddress;
    @Column(name = "origin_lat")
    private double originLat;
    @Column(name = "origin_lng")
    private double originLng;
    @Column(name = "destination_address")
    private String destinationAddress;
    @Column(name = "destination_lat")
    private double destinationLat;
    @Column(name = "destination_lng")
    private double destinationLng;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "route_id", nullable = false)
    @OrderBy("sequence ASC")
    @BatchSize(size = 50)
    @Builder.Default
    private List<RouteStop> stops = new ArrayList<>();

    @Column(name = "total_distance_km")
    private double totalDistanceKm;
    @Column(name = "estimated_duration_min")
    private int estimatedDurationMin;
    @Enumerated(EnumType.STRING)
    private RouteStatus status;
    @Column(name = "driver_id")
    private String driverId;
    @Column(name = "vehicle_id")
    private String vehicleId;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "route_shipments", joinColumns = @JoinColumn(name = "route_id"))
    @Column(name = "shipment_id")
    @BatchSize(size = 50)
    @Builder.Default
    private List<String> shipmentIds = new ArrayList<>();

    @Column(name = "scheduled_date")
    private LocalDate scheduledDate;
    @Column(name = "departure_time")
    private String departureTime;
    @Column(name = "return_warehouse_id")
    private String returnWarehouseId;
    @Enumerated(EnumType.STRING)
    @Builder.Default
    private ShipmentPriority priority = ShipmentPriority.STANDARD;
    private String description;
    @Column(name = "driving_duration_min")
    private int drivingDurationMin;
    @Column(name = "service_duration_min")
    private int serviceDurationMin;
    @Column(name = "estimated_completion_time")
    private String estimatedCompletionTime;
    @Column(name = "distance_source")
    private String distanceSource;
    @Column(name = "calculation_metadata")
    private String calculationMetadata;
    @Column(name = "started_at")
    private LocalDateTime startedAt;
    @Column(name = "completed_at")
    private LocalDateTime completedAt;
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    private boolean optimized;
    @Column(name = "original_distance_km")
    private double originalDistanceKm;

    @Version
    @Builder.Default
    private Long version = 0L;

    @Transient
    private String driverName;

    @Transient
    private String vehicleRegistrationNumber;
}
