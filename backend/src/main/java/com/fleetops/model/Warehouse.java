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
@Table(name = "warehouses")
public class Warehouse {
    @Id
    private String id; // WH-001
    private String name;
    private String address;
    private String city;
    private String state;
    private double lat;
    private double lng;
    @Column(name="manager_name")
    private String managerName;
    private String phone;
    @Column(name="total_capacity_m3")
    private double totalCapacityM3;
    @Column(name="occupied_capacity_m3")
    private double occupiedCapacityM3;
    @Enumerated(EnumType.STRING)
    private WarehouseStatus status; // ACTIVE, INACTIVE, MAINTENANCE
    private LocalDateTime createdAt;

    @Transient
    private double availableCapacityM3;

    @Transient
    private long activeShipmentsCount;

    @Version
    @Builder.Default
    private Long version = 0L;
}
