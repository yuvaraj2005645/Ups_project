package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FleetUtilizationInsightsResponse {
    private String evaluationPeriod;
    private int totalFleetCount;
    private double averageFleetWeightUtilization;
    private double averageFleetVolumeUtilization;
    @Builder.Default
    private List<VehicleInsight> underutilizedVehicles = new ArrayList<>();
    @Builder.Default
    private List<VehicleInsight> heavilyLoadedVehicles = new ArrayList<>();
    private String administrativeRecommendation;
    private AiMetadata metadata;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class VehicleInsight {
        private String vehicleId;
        private String registrationNumber;
        private String model;
        private String type;
        private double currentWeightKg;
        private double maxWeightKg;
        private double weightUtilizationPercent;
        private double currentVolumeM3;
        private double maxVolumeM3;
        private double volumeUtilizationPercent;
        private String status;
        private String observation;
        private String suggestion;
    }
}
