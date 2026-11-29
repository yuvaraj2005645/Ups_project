package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class AssignmentConflictDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CheckRequest {
        private String vehicleId;
        private String driverId;
        @Builder.Default
        private List<String> shipmentIds = new ArrayList<>();
        private Double weightKg;
        private Double volumeM3;
        private LocalDate scheduledDate;
        private String routeId;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CheckResponse {
        private boolean hasConflict;
        private boolean blocking; // Hard constraint violated
        @Builder.Default
        private List<ConflictDetail> conflicts = new ArrayList<>();
        private String summary;
        private AiMetadata metadata;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ConflictDetail {
        private String type; // "WEIGHT_EXCEEDED", "VOLUME_EXCEEDED", "DRIVER_ALREADY_ASSIGNED", "VEHICLE_ALREADY_ASSIGNED", "DRIVER_UNAVAILABLE", "VEHICLE_UNAVAILABLE", "DATE_MISMATCH"
        private String severity; // "HARD_BLOCK" vs "WARNING"
        private String message;
        private String suggestedAlternative;
    }
}
