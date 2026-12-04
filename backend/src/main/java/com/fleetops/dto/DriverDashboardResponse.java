package com.fleetops.dto;

import com.fleetops.model.Delivery;
import com.fleetops.model.DriverVerificationStatus;
import com.fleetops.model.Notification;
import com.fleetops.model.RouteStop;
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
public class DriverDashboardResponse {
    private DriverRouteDTO.DriverSummary driver;
    private DriverVerificationStatus verificationStatus;
    private DriverRouteDTO.VehicleSummary vehicle;
    private DriverRouteDTO activeRoute;
    @Builder.Default
    private List<DriverRouteDTO> assignedRoutes = new ArrayList<>();
    @Builder.Default
    private List<Delivery> deliveries = new ArrayList<>();
    @Builder.Default
    private List<Notification> recentUpdates = new ArrayList<>();

    private long assignedRoutesCount;
    private long assignedShipmentsCount;
    private long pendingDeliveriesCount;
    private long completedDeliveriesCount;
    private long failedDeliveriesCount;
    private RouteStop nextStop;
    private String todaysPriority;
    private LocalDate upcomingDeadline;
}
