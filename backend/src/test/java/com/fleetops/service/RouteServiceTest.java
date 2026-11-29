package com.fleetops.service;

import com.fleetops.dto.CreateRouteRequest;
import com.fleetops.dto.StopRequest;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.Route;
import com.fleetops.model.RouteStatus;
import com.fleetops.repository.DriverRepository;
import com.fleetops.repository.RouteRepository;
import com.fleetops.repository.VehicleRepository;
import com.fleetops.repository.WarehouseRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class RouteServiceTest {

    @Mock
    private RouteRepository routeRepository;

    @Mock
    private WarehouseRepository warehouseRepository;

    @Mock
    private DriverRepository driverRepository;

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private DriverService driverService;

    @Mock
    private VehicleService vehicleService;

    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private RouteService routeService;

    @Test
    @DisplayName("Create route should persist route with stops and shipmentIds")
    void createRouteWithStops() {
        StopRequest stop1 = StopRequest.builder()
                .sequence(1)
                .address("123 First Ave")
                .city("Chennai")
                .lat(13.0827)
                .lng(80.2707)
                .shipmentId("SH-1001")
                .build();

        CreateRouteRequest req = CreateRouteRequest.builder()
                .name("Morning Hub Route")
                .warehouseId("WH-01")
                .originName("Central Warehouse")
                .scheduledDate(LocalDate.now())
                .driverId("DR-01")
                .vehicleId("VH-01")
                .shipmentIds(List.of("SH-1001"))
                .stops(List.of(stop1))
                .build();

        when(routeRepository.save(any(Route.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Route created = routeService.create(req);

        assertNotNull(created);
        assertEquals("Morning Hub Route", created.getName());
        assertEquals(RouteStatus.PLANNED, created.getStatus());
        assertEquals(1, created.getStops().size());
        assertEquals("123 First Ave", created.getStops().get(0).getAddress());
        assertEquals(1, created.getShipmentIds().size());
        assertEquals("SH-1001", created.getShipmentIds().get(0));
        verify(routeRepository).save(any(Route.class));
    }

    @Test
    @DisplayName("GetById should throw ResourceNotFoundException when route is missing")
    void getByIdNotFound() {
        when(routeRepository.findById("RT-UNKNOWN")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> routeService.getById("RT-UNKNOWN"));
    }
}
