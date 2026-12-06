package com.fleetops.dto;

import com.fleetops.model.StopStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StopRequest {
    private int sequence;
    private Integer sequenceOrder;
    private String address;
    private String city;
    private double lat;
    private double lng;
    private String shipmentId;
    private String estimatedArrival;
    private StopStatus status;
    private String notes;
    private Boolean pinned;

    public int effectiveSequence(int fallbackIndex) {
        if (sequence > 0) return sequence;
        if (sequenceOrder != null && sequenceOrder > 0) return sequenceOrder;
        return fallbackIndex;
    }
}
