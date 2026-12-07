package com.fleetops.dto;

import com.fleetops.model.ShipmentPriority;
import com.fleetops.model.VehicleType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AllocateVehicleRequest {
    private String shipmentId;
    private double weightKg;
    private double volumeM3;
    private ShipmentPriority priority;
    private VehicleType vehicleType; // optional
}
