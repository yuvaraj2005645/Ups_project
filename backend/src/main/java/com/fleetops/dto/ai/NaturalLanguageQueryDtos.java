package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

public class NaturalLanguageQueryDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Request {
        @NotBlank(message = "Question or query is required")
        private String query;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Response {
        private String originalQuery;
        private String answer;
        private String dataContext;
        private int supportingRecordsCount;
        private boolean supportedByData;
        private Object supportingData;
        private AiMetadata metadata;
    }
}
