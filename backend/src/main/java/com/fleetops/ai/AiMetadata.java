package com.fleetops.ai;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiMetadata {
    private String provider;
    private String model;
    private String executionMode; // e.g. "AI_MODEL" or "DETERMINISTIC_ENGINE"
    private String dataBasis;
    private boolean prototypeEstimate;
    private LocalDateTime generatedAt;
}
