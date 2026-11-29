package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnomalyDetectionResponse {
    private int anomaliesFound;
    private String evaluationScope;
    @Builder.Default
    private List<AnomalyItem> anomalies = new ArrayList<>();
    private AiMetadata metadata;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class AnomalyItem {
        private String id;
        private String anomalyType; // "REPEATED_DELIVERY_FAILURE", "EXCESSIVE_ROUTE_DISTANCE", "FREQUENT_VEHICLE_DOWNTIME"
        private String severity; // "CRITICAL", "WARNING", "INFO"
        private String title;
        private String description;
        private String affectedEntityId;
        private String entityType; // "VEHICLE", "ROUTE", "SHIPMENT"
        private String evidence;
        private String targetUrl;
        private LocalDateTime detectedAt;
    }
}
