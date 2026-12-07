package com.fleetops.dto;

import com.fleetops.model.RouteStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateRouteRequest {
    private String name;
    private String warehouseId;
    private String originName;
    private String originAddress;
    private Double originLat;
    private Double originLng;
    private String destinationAddress;
    private Double destinationLat;
    private Double destinationLng;
    private Double totalDistanceKm;
    private Integer estimatedDurationMin;
    private List<StopRequest> stops;
    private List<StopRequest> waypoints;
    private RouteStatus status;
    private String driverId;
    private String vehicleId;
    private List<String> shipmentIds;
    private LocalDate scheduledDate;
}
