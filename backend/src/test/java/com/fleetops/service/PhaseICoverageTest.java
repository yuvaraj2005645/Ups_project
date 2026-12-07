package com.fleetops.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleetops.ai.GeminiAiClient;
import com.fleetops.dto.AssignRouteRequest;
import com.fleetops.dto.SystemSettingsDto;
import com.fleetops.exception.ValidationException;
import com.fleetops.model.*;
import com.fleetops.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PhaseICoverageTest {

    @Test
    void systemSettingsServiceMergesDefaultsAndPersistsChanges() {
        AppSettingRepository repo = mock(AppSettingRepository.class);
        AuditLogService auditLogService = mock(AuditLogService.class);
        SystemSettingsService service = new SystemSettingsService(repo, auditLogService);

        when(repo.findAll()).thenReturn(List.of(
                AppSetting.builder().key("companyName").value("Custom Fleet").build(),
                AppSetting.builder().key("capacityThresholdAlert").value("85").build()
        ));

        SystemSettingsDto loaded = service.getSettings();
        assertEquals("Custom Fleet", loaded.getCompanyName());
        assertEquals(85, loaded.getCapacityThresholdAlert());
        assertEquals("METRIC", loaded.getUnitSystem());

        SystemSettingsDto updated = service.updateSettings(SystemSettingsDto.builder()
                .companyName("FleetOps Prime")
                .supportEmail("support@fleetops.com")
                .timezone("UTC")
                .currency("USD ($)")
                .unitSystem("metric")
                .emailNotifications(false)
                .capacityThresholdAlert(92)
                .licenseExpiryWarningDays(30)
                .defaultMapLat(12.9716)
                .defaultMapLng(77.5946)
                .defaultMapZoom(12)
                .build(), "admin@fleetops.com");

        verify(repo).saveAll(anyList());
        verify(auditLogService).recordCurrent(eq("SETTINGS_UPDATED"), eq("SETTINGS"), eq("SYSTEM"), anyString());
        assertNotNull(updated);
    }

    @Test
    @SuppressWarnings("unchecked")
    void auditLogServiceUsesSpecificationForFilteredQueries() {
        AuditLogRepository repo = mock(AuditLogRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        AuditLogService service = new AuditLogService(repo, userRepo);

        AuditLog log = AuditLog.builder().id("AUD-1").entityType("ROUTE").action("ROUTE_CREATED").build();
        when(repo.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(log));
        when(repo.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of(log));

        assertEquals(1, service.getAll(null, null, null).size());
        verify(repo).findAllByOrderByCreatedAtDesc();

        assertEquals(1, service.getAll("ROUTE", "ROUTE_CREATED", "hub").size());
        verify(repo).findAll(any(Specification.class), any(Sort.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void shipmentServiceGetAllQueriesSpecificationSorted() {
        ShipmentRepository repo = mock(ShipmentRepository.class);
        ShipmentService service = new ShipmentService(
                repo,
                mock(CustomerRepository.class),
                mock(DeliveryRepository.class),
                mock(RouteRepository.class),
                mock(ShipmentHistoryRepository.class),
                mock(NotificationService.class),
                mock(VehicleService.class),
                mock(DriverService.class),
                mock(AuditLogService.class)
        );
        when(repo.findAll(any(Specification.class), any(Sort.class))).thenReturn(List.of());

        List<Shipment> res = service.getAll(ShipmentStatus.PENDING, "DR-01", null, null, ShipmentPriority.HIGH);
        assertTrue(res.isEmpty());
        ArgumentCaptor<Sort> sortCaptor = ArgumentCaptor.forClass(Sort.class);
        verify(repo).findAll(any(Specification.class), sortCaptor.capture());
        assertEquals(Sort.Direction.DESC, sortCaptor.getValue().getOrderFor("createdAt").getDirection());
    }

    @Test
    void warehouseServiceGetByIdUsesTargetedWarehouseQuery() {
        WarehouseRepository whRepo = mock(WarehouseRepository.class);
        ShipmentRepository shRepo = mock(ShipmentRepository.class);
        WarehouseService service = new WarehouseService(whRepo);
        ReflectionTestUtils.setField(service, "shipmentRepository", shRepo);

        Warehouse wh = Warehouse.builder().id("WH-01").totalCapacityM3(1000).occupiedCapacityM3(200).build();
        when(whRepo.findById("WH-01")).thenReturn(Optional.of(wh));
        when(shRepo.findByWarehouseId("WH-01")).thenReturn(List.of(
                Shipment.builder().id("SH-1").warehouseId("WH-01").status(ShipmentStatus.IN_TRANSIT).build(),
                Shipment.builder().id("SH-2").warehouseId("WH-01").status(ShipmentStatus.DELIVERED).build()
        ));

        Warehouse result = service.getById("WH-01");
        assertEquals(1L, result.getActiveShipmentsCount());
        assertEquals(800.0, result.getAvailableCapacityM3());
        verify(shRepo).findByWarehouseId("WH-01");
        verify(shRepo, never()).findAll();
    }

    @Test
    void routeServiceAssignRejectsMissingRouteIdCleanly() {
        RouteService service = new RouteService(
                mock(RouteRepository.class),
                mock(WarehouseRepository.class),
                mock(DriverRepository.class),
                mock(VehicleRepository.class),
                mock(DriverService.class),
                mock(VehicleService.class),
                mock(AuditLogService.class)
        );

        assertThrows(ValidationException.class, () -> service.assign(AssignRouteRequest.builder().driverId("DR-01").build()));
    }

    @Test
    void geminiAiClientReportsLocalEngineWhenApiKeyMissing() {
        GeminiAiClient client = new GeminiAiClient(true, "", "gemini-2.5-flash", 5000, new ObjectMapper());
        assertFalse(client.isAvailable());
        assertEquals("FleetOps Local Engine", client.getProviderName());
        assertEquals("rule-based-deterministic-v1", client.getModelName());
        assertTrue(client.prompt("sys", "user").isEmpty());
        assertTrue(client.promptStrict("sys", "user").isEmpty());
    }
}
