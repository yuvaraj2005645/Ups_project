package com.fleetops.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateDeliveryRequest {
    private String driverId;
    private String vehicleId;
    private String routeId;
    private String destinationAddress;
    private String destinationCity;
    private LocalDate scheduledDate;
    private String receiverName;
    private String remarks;
}
