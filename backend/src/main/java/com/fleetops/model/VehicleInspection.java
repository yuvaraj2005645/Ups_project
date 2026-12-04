package com.fleetops.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "vehicle_inspections")
public class VehicleInspection {
    @Id
    private String id;

    @Column(name = "driver_id", nullable = false)
    private String driverId;

    @Column(name = "vehicle_id")
    private String vehicleId;

    @Column(name = "route_id")
    private String routeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tyres_status", nullable = false)
    private InspectionItemStatus tyresStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "brakes_status", nullable = false)
    private InspectionItemStatus brakesStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "headlights_status", nullable = false)
    private InspectionItemStatus headlightsStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "indicators_status", nullable = false)
    private InspectionItemStatus indicatorsStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "fuel_level_status", nullable = false)
    private InspectionItemStatus fuelLevelStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "mirrors_status", nullable = false)
    private InspectionItemStatus mirrorsStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_condition_status", nullable = false)
    private InspectionItemStatus vehicleConditionStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "documents_status", nullable = false)
    private InspectionItemStatus documentsStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "overall_status", nullable = false)
    private InspectionItemStatus overallStatus;

    private String notes;

    @Column(name = "inspected_at", nullable = false)
    private LocalDateTime inspectedAt;
}
