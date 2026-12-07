package com.fleetops.dto;

import com.fleetops.model.DriverStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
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
    @Size(max = 255, message = "Full name cannot exceed 255 characters")
    private String name;

    @Size(max = 30, message = "Mobile phone number cannot exceed 30 characters")
    private String phone;

    @Size(max = 1000, message = "Street address cannot exceed 1000 characters")
    private String address;

    @Size(max = 100, message = "City cannot exceed 100 characters")
    private String city;

    @Size(max = 100, message = "Emergency contact cannot exceed 100 characters")
    private String emergencyContact;

    @Size(max = 100, message = "Driving license number cannot exceed 100 characters")
    private String licenseNumber;

    @Size(max = 50, message = "License class/type cannot exceed 50 characters")
    private String licenseType;

    private LocalDate licenseExpiry;

    @Min(value = 0, message = "Driving experience years cannot be negative")
    @Max(value = 60, message = "Driving experience years cannot exceed 60")
    private Integer experienceYears;

    private String licenseDocumentData;

    @Size(max = 255, message = "License document filename cannot exceed 255 characters")
    private String licenseDocumentName;

    @Size(max = 100, message = "License document type cannot exceed 100 characters")
    private String licenseDocumentType;

    private String profilePhotoData;
    private Boolean submitForVerification;
    private DriverStatus status;
}
