package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
import com.fleetops.model.ShipmentStatus;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

public class VoiceUpdateDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ParseRequest {
        @NotBlank(message = "Spoken text or transcript is required")
        private String speechText;
        private String driverId;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ParseResponse {
        private String originalTranscript;
        private String identifiedShipmentId;
        private ShipmentStatus currentStatus;
        private ShipmentStatus proposedStatus;
        private String remarks;
        private boolean validTransition;
        private String validationMessage;
        @Builder.Default
        private List<String> allowedTransitions = new ArrayList<>();
        private boolean confirmationRequired;
        private AiMetadata metadata;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ConfirmRequest {
        @NotBlank(message = "Shipment ID is required")
        private String shipmentId;

        private ShipmentStatus confirmedStatus;
        private String remarks;
    }
}
