package com.fleetops.dto;

import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SystemSettingsDto {

    @NotBlank(message = "Company name is required")
    @Size(max = 120, message = "Company name must not exceed 120 characters")
    private String companyName;

    @NotBlank(message = "Support email is required")
    @Email(message = "Support email must be a valid email address")
    @Size(max = 150, message = "Support email must not exceed 150 characters")
    private String supportEmail;

    @NotBlank(message = "Timezone is required")
    @Size(max = 80, message = "Timezone must not exceed 80 characters")
    private String timezone;

    @NotBlank(message = "Currency is required")
    @Size(max = 40, message = "Currency must not exceed 40 characters")
    private String currency;

    @NotBlank(message = "Unit system is required")
    @Pattern(regexp = "METRIC|IMPERIAL", message = "Unit system must be METRIC or IMPERIAL")
    private String unitSystem;

    private boolean emailNotifications;

    @Min(value = 50, message = "Capacity alert threshold must be between 50% and 100%")
    @Max(value = 100, message = "Capacity alert threshold must be between 50% and 100%")
    private int capacityThresholdAlert;

    @Min(value = 7, message = "License expiry warning days must be between 7 and 365")
    @Max(value = 365, message = "License expiry warning days must be between 7 and 365")
    private int licenseExpiryWarningDays;

    @DecimalMin(value = "-90.0", message = "Latitude must be between -90 and 90")
    @DecimalMax(value = "90.0", message = "Latitude must be between -90 and 90")
    private double defaultMapLat;

    @DecimalMin(value = "-180.0", message = "Longitude must be between -180 and 180")
    @DecimalMax(value = "180.0", message = "Longitude must be between -180 and 180")
    private double defaultMapLng;

    @Min(value = 1, message = "Default map zoom must be between 1 and 20")
    @Max(value = 20, message = "Default map zoom must be between 1 and 20")
    private int defaultMapZoom;
}
