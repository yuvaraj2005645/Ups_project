package com.fleetops.dto;

import com.fleetops.model.RouteStatus;
import com.fleetops.model.ShipmentPriority;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateRouteRequest {
    @NotBlank(message = "Route name is required")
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
    private Double originalDistanceKm;
    private Boolean optimized;
    private RouteStatus status;

    @Builder.Default
    private List<StopRequest> stops = new ArrayList<>();

    @Builder.Default
    private List<StopRequest> waypoints = new ArrayList<>();

    private LocalDate scheduledDate;
    private String departureTime;
    private String returnWarehouseId;
    private ShipmentPriority priority;
    private String description;
    private Integer drivingDurationMin;
    private Integer serviceDurationMin;
    private String estimatedCompletionTime;
    private String distanceSource;
    private String calculationMetadata;
    private String driverId;
    private String vehicleId;

    @Builder.Default
    private List<String> shipmentIds = new ArrayList<>();
}
