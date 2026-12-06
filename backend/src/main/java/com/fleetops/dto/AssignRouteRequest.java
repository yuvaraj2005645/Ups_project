package com.fleetops.dto;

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
public class AssignRouteRequest {
    private String routeId;

    @NotBlank(message = "Driver ID is required")
    private String driverId;

    @NotBlank(message = "Vehicle ID is required")
    private String vehicleId;

    @Builder.Default
    private List<String> shipmentIds = new ArrayList<>();

    /**
     * When true (default in Shipment Assignment Wizard), preserves existing route shipments & stops
     * and appends any new shipmentIds/stops without creating duplicates.
     */
    private Boolean appendShipments;

    private List<StopRequest> stops;

    private Double totalDistanceKm;

    private Integer estimatedDurationMin;

    private LocalDate scheduledDate;
}
