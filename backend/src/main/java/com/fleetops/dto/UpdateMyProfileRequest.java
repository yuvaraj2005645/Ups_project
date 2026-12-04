package com.fleetops.dto;

import com.fleetops.model.DriverStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateMyProfileRequest {
    private String name;
    private String phone;
    private String address;
    private String city;
    private String emergencyContact;
    private String licenseNumber;
    private String licenseType;
    private LocalDate licenseExpiry;
    private Integer experienceYears;
    private String licenseDocumentData;
    private String licenseDocumentName;
    private String licenseDocumentType;
    private String profilePhotoData;
    private Boolean submitForVerification;
    private DriverStatus status;
}
