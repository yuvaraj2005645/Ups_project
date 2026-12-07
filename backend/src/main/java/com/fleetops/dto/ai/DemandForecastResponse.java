package com.fleetops.dto.ai;

import com.fleetops.ai.AiMetadata;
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
public class DemandForecastResponse {
    private String forecastPeriod; // e.g. "Next 7 Days"
    private boolean demonstrationForecast; // true when history is limited/sample
    private String dataBasis; // explains records basis
    private int historicalRecordsSampled;
    @Builder.Default
    private List<ForecastDataPoint> projections = new ArrayList<>();
    private String disclaimer;
    private AiMetadata metadata;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ForecastDataPoint {
        private LocalDate date;
        private String dayOfWeek;
        private int projectedShipmentCount;
        private double projectedWeightKg;
        private double projectedVolumeM3;
        private int confidenceBandLow;
        private int confidenceBandHigh;
        private String highDemandWarehouse;
    }
}
