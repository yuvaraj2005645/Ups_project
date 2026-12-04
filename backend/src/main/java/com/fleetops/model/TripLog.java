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
@Table(name = "trip_logs")
public class TripLog {
    @Id
    private String id;

    @Column(name = "driver_id", nullable = false)
    private String driverId;

    @Column(name = "route_id")
    private String routeId;

    @Column(name = "vehicle_id")
    private String vehicleId;

    @Column(name = "start_odometer_km", nullable = false)
    private double startOdometerKm;

    @Column(name = "end_odometer_km", nullable = false)
    private double endOdometerKm;

    @Column(name = "distance_travelled_km", nullable = false)
    private double distanceTravelledKm;

    @Column(name = "fuel_quantity_liters")
    private double fuelQuantityLiters;

    @Column(name = "fuel_expense")
    private double fuelExpense;

    private String remarks;

    @Column(name = "logged_at", nullable = false)
    private LocalDateTime loggedAt;
}
