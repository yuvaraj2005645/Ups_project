package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

public class ReportSummaryDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Request {
        private String dateRange; // "today", "week", "month", "all"
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Response {
        private String dateRange;
        private String executiveSummary;
        @Builder.Default
        private List<String> keyHighlights = new ArrayList<>();
        @Builder.Default
        private List<String> operationalIssues = new ArrayList<>();
        @Builder.Default
        private List<String> actionableRecommendations = new ArrayList<>();
        private String dataBasis;
        private AiMetadata metadata;
    }
}
