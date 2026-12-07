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
@Table(name = "shipment_history")
public class ShipmentHistory {
    @Id
    private String id;
    @Column(name="shipment_id")
    private String shipmentId;
    @Enumerated(EnumType.STRING)
    @Column(name="from_status")
    private ShipmentStatus fromStatus;
    @Enumerated(EnumType.STRING)
    @Column(name="to_status")
    private ShipmentStatus toStatus;
    private String remarks;
    private String updatedBy;
    private LocalDateTime timestamp;
}
