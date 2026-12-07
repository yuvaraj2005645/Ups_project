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
public class DispatcherWorkloadSummaryResponse {
    private int delayedShipmentsCount;
    private int unavailableVehiclesCount;
    private int unresolvedConflictsCount;
    private int incompletePodDeliveriesCount;
    @Builder.Default
    private List<WorkloadItem> urgentActionItems = new ArrayList<>();
    private String executiveSummary;
    private AiMetadata metadata;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class WorkloadItem {
        private String id;
        private String type; // "DELAYED_SHIPMENT", "VEHICLE_MAINTENANCE", "ASSIGNMENT_CONFLICT", "INCOMPLETE_POD"
        private String title;
        private String description;
        private String severity; // "HIGH", "MEDIUM", "LOW"
        private String entityType; // "SHIPMENT", "VEHICLE", "ROUTE", "DELIVERY"
        private String entityId;
        private String targetUrl; // deep link into existing page
    }
}
