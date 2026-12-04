package com.fleetops.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChartAnalyticsResponse {
    private String chartId;
    private String range;
    private String fromDate;
    private String toDate;
    private String resolvedRangeLabel;
    private boolean dateFilterSupported;
    private Map<String, Object> summary;
    private List<Map<String, Object>> seriesData;
    private List<Map<String, Object>> records;
    private List<String> availableStatuses;
    private List<String> availableCategories;
}
