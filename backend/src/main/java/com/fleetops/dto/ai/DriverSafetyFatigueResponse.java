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
public class DriverSafetyFatigueResponse {
    private String driverId;
    private String driverName;
    private int plannedStopsCount;
    private double totalDistanceKm;
    private int estimatedDurationMin;
    private double currentAssignedWeightKg;
    private String riskLevel; // "NORMAL", "MODERATE_WORKLOAD", "ELEVATED_FATIGUE_RISK"
    @Builder.Default
    private List<String> contributingFactors = new ArrayList<>();
    private String advisoryNote;
    private boolean dispatcherReviewRecommended;
    private AiMetadata metadata;
}
