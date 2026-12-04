package com.fleetops.service;

import com.fleetops.dto.SystemSettingsDto;
import com.fleetops.model.AppSetting;
import com.fleetops.repository.AppSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class SystemSettingsService {

    private final AppSettingRepository appSettingRepository;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public SystemSettingsDto getSettings() {
        Map<String, String> values = appSettingRepository.findAll().stream()
                .collect(Collectors.toMap(AppSetting::getKey, AppSetting::getValue, (a, b) -> b));

        return SystemSettingsDto.builder()
                .companyName(values.getOrDefault("companyName", "FleetOps Logistics Enterprise"))
                .supportEmail(values.getOrDefault("supportEmail", "operations@fleetops.com"))
                .timezone(values.getOrDefault("timezone", "Asia/Kolkata (IST)"))
                .currency(values.getOrDefault("currency", "INR (\u20B9)"))
                .unitSystem(values.getOrDefault("unitSystem", "METRIC"))
                .emailNotifications(Boolean.parseBoolean(values.getOrDefault("emailNotifications", "true")))
                .capacityThresholdAlert(parseInt(values.get("capacityThresholdAlert"), 90))
                .licenseExpiryWarningDays(parseInt(values.get("licenseExpiryWarningDays"), 60))
                .defaultMapLat(parseDouble(values.get("defaultMapLat"), 13.0827))
                .defaultMapLng(parseDouble(values.get("defaultMapLng"), 80.2707))
                .defaultMapZoom(parseInt(values.get("defaultMapZoom"), 11))
                .build();
    }

    public SystemSettingsDto updateSettings(SystemSettingsDto dto, String updatedByEmail) {
        OffsetDateTime now = OffsetDateTime.now();
        String actor = (updatedByEmail != null && !updatedByEmail.isBlank()) ? updatedByEmail : "admin";

        Map<String, String> updates = Map.ofEntries(
                Map.entry("companyName", dto.getCompanyName().trim()),
                Map.entry("supportEmail", dto.getSupportEmail().trim()),
                Map.entry("timezone", dto.getTimezone().trim()),
                Map.entry("currency", dto.getCurrency().trim()),
                Map.entry("unitSystem", dto.getUnitSystem().trim().toUpperCase()),
                Map.entry("emailNotifications", String.valueOf(dto.isEmailNotifications())),
                Map.entry("capacityThresholdAlert", String.valueOf(dto.getCapacityThresholdAlert())),
                Map.entry("licenseExpiryWarningDays", String.valueOf(dto.getLicenseExpiryWarningDays())),
                Map.entry("defaultMapLat", String.valueOf(dto.getDefaultMapLat())),
                Map.entry("defaultMapLng", String.valueOf(dto.getDefaultMapLng())),
                Map.entry("defaultMapZoom", String.valueOf(dto.getDefaultMapZoom()))
        );

        List<AppSetting> entities = new ArrayList<>();
        updates.forEach((k, v) -> entities.add(AppSetting.builder()
                .key(k)
                .value(v)
                .updatedBy(actor)
                .updatedAt(now)
                .build()));

        appSettingRepository.saveAll(entities);
        auditLogService.recordCurrent("SETTINGS_UPDATED", "SETTINGS", "SYSTEM",
                "System configuration updated by " + actor);
        return getSettings();
    }

    private int parseInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private double parseDouble(String raw, double fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
