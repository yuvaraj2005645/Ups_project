package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

public class SmartPodDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CheckRequest {
        private String deliveryId;
        private String shipmentId;
        private String receiverName;
        private String receiverPhone;
        private String receiverRelationship;
        private String signatureBase64;
        private String proofPhotoBase64;
        private String remarks;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CheckResponse {
        private boolean complete;
        @Builder.Default
        private List<String> missingFields = new ArrayList<>();
        private boolean signatureProvided;
        private boolean photoProvided;
        private int readinessScorePercent;
        private String readinessAssessment;
        private String verificationDisclaimer; // Explicit disclaimer: technical format check only
        private AiMetadata metadata;
    }
}
