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
@Table(name = "customers")
public class Customer {
    @Id
    private String id; // CU-001
    private String name;
    private String email;
    private String phone;
    private String address;
    private String city;
    private String state;
    private String pincode;
    @Enumerated(EnumType.STRING)
    private CustomerType type; // INDIVIDUAL, BUSINESS, ENTERPRISE
    @Column(name="registered_at")
    private LocalDateTime registeredAt;
    private boolean active;

    @Transient
    private long shipmentsCount;

    @Transient
    private long completedShipments;
}
