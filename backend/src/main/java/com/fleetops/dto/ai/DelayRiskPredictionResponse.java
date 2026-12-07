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
public class DelayRiskPredictionResponse {
    private String shipmentId;
    private String customerName;
    private String destinationAddress;
    private LocalDate expectedDeliveryDate;
    private String currentStatus;
    private String riskLevel; // "LOW", "MEDIUM", "HIGH"
    private int riskScorePercent; // 0 - 100
    private boolean ruleBasedEstimate; // explicitly labeled per requirements
    private String evaluationLabel; // e.g. "Rule-based Prototype Risk Score"
    @Builder.Default
    private List<String> contributingFactors = new ArrayList<>();
    private String suggestedAction;
    private boolean outcomeRecorded;
    private AiMetadata metadata;
}
