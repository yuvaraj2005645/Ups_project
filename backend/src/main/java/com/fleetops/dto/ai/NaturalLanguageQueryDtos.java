package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

public class NaturalLanguageQueryDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ConversationTurn {
        private String role;
        private String content;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Request {
        @NotBlank(message = "Question or query is required")
        private String query;
        private String driverId;
        private List<ConversationTurn> history;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Response {
        private String originalQuery;
        private String answer;
        private String dataContext;
        private String authorizedRole;
        private int supportingRecordsCount;
        private boolean supportedByData;
        private Object supportingData;
        private List<String> suggestedFollowUps;
        private AiMetadata metadata;
    }
}
