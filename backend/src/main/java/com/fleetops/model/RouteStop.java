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
@Table(name = "route_stops")
public class RouteStop {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private int sequence;
    private String address;
    private String city;
    private double lat;
    private double lng;

    @Column(name = "shipment_id")
    private String shipmentId;

    @Column(name = "estimated_arrival")
    private String estimatedArrival;

    @Column(name = "actual_arrival")
    private LocalDateTime actualArrival;

    @Enumerated(EnumType.STRING)
    private StopStatus status; // PENDING, ARRIVED, COMPLETED, SKIPPED

    private String notes;
}
