package com.fleetops.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "breakdown_reports")
public class BreakdownReport {
    @Id
    private String id;

    @Column(name = "driver_id", nullable = false)
    private String driverId;

    @Column(name = "vehicle_id")
    private String vehicleId;

    @Column(name = "route_id")
    private String routeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "issue_type", nullable = false)
    private BreakdownIssueType issueType;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "location_text")
    private String locationText;

    private Double lat;
    private Double lng;

    @Column(name = "photo_data", columnDefinition = "TEXT")
    private String photoData;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BreakdownStatus status;

    @Column(name = "dispatcher_notes", columnDefinition = "TEXT")
    private String dispatcherNotes;

    @Column(name = "reported_at", nullable = false)
    private LocalDateTime reportedAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Version
    @Builder.Default
    private Long version = 0L;
}
