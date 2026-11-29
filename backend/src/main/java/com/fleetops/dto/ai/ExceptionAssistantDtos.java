package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

public class ExceptionAssistantDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReportRequest {
        @NotBlank(message = "Shipment ID is required")
        private String shipmentId;

        @NotBlank(message = "Issue type is required")
        private String issueType; // BLOCKED_ROAD, CUSTOMER_UNAVAILABLE, VEHICLE_ISSUE, WEATHER, DAMAGED_PARCEL, OTHER

        @NotBlank(message = "Description of the situation is required")
        private String driverDescription;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ReportResponse {
        private String shipmentId;
        private String customerName;
        private String destinationAddress;
        private String issueType;
        private String structuredSummary;
        @Builder.Default
        private List<String> suggestedSafeNextSteps = new ArrayList<>();
        private boolean dispatcherNotified;
        private String notificationId;
        private boolean requiresDispatcherApproval;
        private String safetyAdvisory;
        private AiMetadata metadata;
    }
}
