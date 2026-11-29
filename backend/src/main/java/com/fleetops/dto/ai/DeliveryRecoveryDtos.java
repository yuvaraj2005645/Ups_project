package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

public class DeliveryRecoveryDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RecoveryRequest {
        private String shipmentId;
        private String vehicleId;
        private String driverId;
        private String reason;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RecoveryResponse {
        private String targetEntityId;
        private String issueDescription;
        @Builder.Default
        private List<RecoverySuggestion> rankedSuggestions = new ArrayList<>();
        private boolean requiresDispatcherApproval;
        private AiMetadata metadata;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RecoverySuggestion {
        private int rank;
        private String actionType; // "REASSIGN_TO_AVAILABLE_VEHICLE", "REASSIGN_DRIVER", "SPLIT_CONSIGNMENT", "RESCHEDULE_NEXT_SLOT"
        private String targetDriverId;
        private String targetDriverName;
        private String targetVehicleId;
        private String targetVehicleRegistration;
        private double availableWeightCapacityKg;
        private double availableVolumeCapacityM3;
        private String reason;
        private Integer estimatedDelayMitigationMin;
        private String status; // "PENDING_APPROVAL"
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ApplyRecoveryRequest {
        @NotBlank(message = "Shipment ID is required")
        private String shipmentId;
        private String newDriverId;
        private String newVehicleId;
        private String remarks;
    }
}
