package com.fleetops.dto;

import com.fleetops.model.BreakdownIssueType;
import com.fleetops.model.BreakdownStatus;
import com.fleetops.model.InspectionItemStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

public class DriverOperationsDtos {

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CreateInspectionRequest {
        private String routeId;
        private String vehicleId;
        @NotNull private InspectionItemStatus tyresStatus;
        @NotNull private InspectionItemStatus brakesStatus;
        @NotNull private InspectionItemStatus headlightsStatus;
        @NotNull private InspectionItemStatus indicatorsStatus;
        @NotNull private InspectionItemStatus fuelLevelStatus;
        @NotNull private InspectionItemStatus mirrorsStatus;
        @NotNull private InspectionItemStatus vehicleConditionStatus;
        @NotNull private InspectionItemStatus documentsStatus;
        private String notes;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CreateBreakdownRequest {
        private String routeId;
        private String vehicleId;
        @NotNull(message = "Issue type is required")
        private BreakdownIssueType issueType;
        @NotBlank(message = "Description is required")
        private String description;
        private String locationText;
        private Double lat;
        private Double lng;
        private String photoData;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class UpdateBreakdownStatusRequest {
        @NotNull(message = "Status is required")
        private BreakdownStatus status;
        private String dispatcherNotes;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class CreateTripLogRequest {
        private String routeId;
        private String vehicleId;
        @NotNull(message = "Starting odometer reading is required")
        private Double startOdometerKm;
        @NotNull(message = "Ending odometer reading is required")
        private Double endOdometerKm;
        private Double fuelQuantityLiters;
        private Double fuelExpense;
        private String remarks;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class DriverShipmentItem {
        private String id;
        private String customerId;
        private String customerName;
        private String customerPhone;
        private String pickupAddress;
        private String deliveryAddress;
        private String packageDescription;
        private double weightKg;
        private double volumeM3;
        private int quantity;
        private String priority;
        private String status;
        private String expectedDeliveryDate;
        private String routeId;
        private String routeName;
        private String vehicleId;
        private String deliveryId;
        private String deliveryStatus;
        private String notes;
        private String createdAt;
        private String updatedAt;
    }
}
