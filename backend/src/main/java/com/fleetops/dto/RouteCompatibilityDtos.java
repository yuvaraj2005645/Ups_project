package com.fleetops.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class RouteCompatibilityDtos {

    private RouteCompatibilityDtos() {}

    public enum CompatibilityStatus {
        COMPATIBLE,
        COMPATIBLE_WITH_WARNING,
        INCOMPATIBLE,
        FULL_CAPACITY,
        PAST_SCHEDULED_DATE,
        ROUTE_COMPLETED,
        ROUTE_CANCELLED,
        INVALID_LOCATION_DATA
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CompatibilityRequest {
        @Builder.Default
        private List<String> shipmentIds = new ArrayList<>();
        @Builder.Default
        private List<String> routeIds = new ArrayList<>();
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class RouteCompatibilityItem {
        private String routeId;
        private String routeName;
        private String routeStatus;
        private String originName;
        private String originAddress;
        private String destinationAddress;
        private LocalDate scheduledDate;
        private CompatibilityStatus compatibilityStatus;
        private boolean compatible;
        private boolean selectable;
        private String summaryReason;
        @Builder.Default
        private List<String> reasons = new ArrayList<>();
        private int existingShipmentCount;
        private int additionalShipmentCount;
        private int existingStopCount;
        private double existingDistanceKm;
        private double additionalDistanceKm;
        private double updatedTotalDistanceKm;
        private double maxCorridorDeviationKm;
        private Double remainingWeightKg;
        private Double remainingVolumeM3;
    }
}
