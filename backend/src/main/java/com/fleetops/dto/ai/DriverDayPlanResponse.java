package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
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
public class DriverDayPlanResponse {
    private String driverId;
    private String driverName;
    private LocalDate shiftDate;
    private String assignedVehicleId;
    private String vehicleRegistration;
    private String assignedRouteId;
    private String routeName;
    private int totalStops;
    private int completedStops;
    private int pendingStops;
    @Builder.Default
    private List<DayPlanItem> stops = new ArrayList<>();
    private String scheduleNotice;
    private AiMetadata metadata;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DayPlanItem {
        private int sequence;
        private String shipmentId;
        private String customerName;
        private String destinationAddress;
        private String city;
        private String expectedTimeWindow; // e.g. "09:00 - 10:30 AM" or "Not specified"
        private String currentStatus;
        private double weightKg;
        private double volumeM3;
        private String priority;
        @Builder.Default
        private List<String> requiredProofItems = new ArrayList<>(); // e.g. ["Recipient Signature", "Receiver Full Name", "Proof Photo"]
        private String stopStatus;
        private String notes;
    }
}
