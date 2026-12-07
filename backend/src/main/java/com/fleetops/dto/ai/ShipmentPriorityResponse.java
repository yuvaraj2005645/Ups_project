package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
import com.fleetops.model.ShipmentPriority;
import com.fleetops.model.ShipmentStatus;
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
public class ShipmentPriorityResponse {
    private int totalEvaluated;
    @Builder.Default
    private List<PrioritizedShipment> prioritizedShipments = new ArrayList<>();
    private AiMetadata metadata;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class PrioritizedShipment {
        private int rank;
        private String shipmentId;
        private String customerName;
        private String destinationAddress;
        private ShipmentPriority priority;
        private ShipmentStatus status;
        private LocalDate expectedDeliveryDate;
        private String delayRiskLevel;
        private int urgencyScore; // 0-100
        private String reasonForRanking;
        private String recommendedNextAction;
    }
}
