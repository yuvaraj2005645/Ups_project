package com.fleetops.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "deliveries")
public class Delivery {
    @Id
    private String id; // DL-001
    @Column(name="shipment_id")
    private String shipmentId;
    @Column(name="driver_id")
    private String driverId;
    @Column(name="vehicle_id")
    private String vehicleId;
    @Column(name="route_id")
    private String routeId;
    @Column(name="destination_address", columnDefinition = "TEXT")
    private String destinationAddress;
    @Column(name="destination_city")
    private String destinationCity;
    @Column(name="scheduled_date")
    private LocalDate scheduledDate;
    @Column(name="delivery_date")
    private LocalDateTime deliveryDate;
    @Enumerated(EnumType.STRING)
    private DeliveryStatus status;
    @Column(name="receiver_name")
    private String receiverName;
    @Column(name="receiver_phone")
    private String receiverPhone;
    @Column(name="receiver_relationship")
    private String receiverRelationship;
    @Column(columnDefinition = "TEXT")
    private String remarks;
    @Column(name="proof_photo_base64", columnDefinition = "TEXT")
    private String proofPhotoBase64;
    @Column(name="signature_base64", columnDefinition = "TEXT")
    private String signatureBase64;
    @Column(name="created_at")
    private LocalDateTime createdAt;
    @Column(name="failure_reason", columnDefinition = "TEXT")
    private String failureReason;
    @Column(name="gps_lat")
    private Double gpsLat;
    @Column(name="gps_lng")
    private Double gpsLng;
    @Column(name="customer_rating")
    private Integer customerRating;
    @Column(name="customer_feedback")
    private String customerFeedback;
    @Column(name="customer_feedback_remarks", columnDefinition = "TEXT")
    private String customerFeedbackRemarks;

    @Version
    @Builder.Default
    private Long version = 0L;

    @Transient
    private String customerName;
}
