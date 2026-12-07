package com.fleetops.performance;

import com.fleetops.model.*;
import com.fleetops.repository.*;
import com.fleetops.security.AuthLookupCache;
import com.fleetops.security.FleetOpsUserDetails;
import com.fleetops.security.JwtAuthFilter;
import com.fleetops.security.JwtUtil;
import com.fleetops.security.UserDetailsServiceImpl;
import com.fleetops.service.CustomerService;
import com.fleetops.service.RouteService;
import com.fleetops.service.VehicleService;
import com.fleetops.service.WarehouseService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PerformanceOptimizationTest {

    @Test
    @DisplayName("AuthLookupCache caches users and sessions and evicts deterministically on mutation")
    void authLookupCacheEvictionAndThrottling() {
        AuthLookupCache cache = new AuthLookupCache();
        FleetOpsUserDetails details = new FleetOpsUserDetails(
                "USR-1",
                "admin@fleetops.com",
                "hash",
                true,
                2L,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );

        cache.putUser(details);
        assertSame(details, cache.getUser("ADMIN@fleetops.com"));

        LocalDateTime now = LocalDateTime.now();
        AuthLookupCache.CachedSession session = cache.putSession("SES-1", "USR-1", now.plusHours(4), now);
        assertNotNull(cache.getSession("SES-1"));
        assertFalse(cache.shouldTouchLastActivity(session), "Recently touched session should be throttled");

        cache.evictUserId("USR-1");
        assertNull(cache.getUser("admin@fleetops.com"));
        assertNull(cache.getSession("SES-1"));
    }

    @Test
    @DisplayName("JwtAuthFilter reuses cached UserDetails and active session across repeat requests")
    void jwtAuthFilterUsesAuthLookupCacheAcrossRepeatedRequests() throws Exception {
        SecurityContextHolder.clearContext();
        JwtUtil jwtUtil = mock(JwtUtil.class);
        UserDetailsServiceImpl userDetailsService = mock(UserDetailsServiceImpl.class);
        UserSessionRepository sessionRepo = mock(UserSessionRepository.class);
        AuthLookupCache authCache = new AuthLookupCache();

        JwtAuthFilter filter = new JwtAuthFilter(jwtUtil, userDetailsService);
        ReflectionTestUtils.setField(filter, "userSessionRepository", sessionRepo);
        ReflectionTestUtils.setField(filter, "authLookupCache", authCache);

        FleetOpsUserDetails userDetails = new FleetOpsUserDetails(
                "USR-10", "dispatch@fleetops.com", "pw", true, 1L,
                List.of(new SimpleGrantedAuthority("ROLE_DISPATCHER")));
        UserSession activeSession = UserSession.builder()
                .id("SES-10")
                .userId("USR-10")
                .revoked(false)
                .expiresAt(LocalDateTime.now().plusHours(2))
                .lastActivityAt(LocalDateTime.now())
                .build();

        when(jwtUtil.validateToken("tok-10")).thenReturn(true);
        when(jwtUtil.extractEmail("tok-10")).thenReturn("dispatch@fleetops.com");
        when(jwtUtil.extractTokenVersion("tok-10")).thenReturn(1L);
        when(jwtUtil.extractSessionId("tok-10")).thenReturn("SES-10");
        when(userDetailsService.loadUserByUsername("dispatch@fleetops.com")).thenReturn(userDetails);
        when(sessionRepo.findByIdAndRevokedFalse("SES-10")).thenReturn(Optional.of(activeSession));

        for (int i = 0; i < 3; i++) {
            SecurityContextHolder.clearContext();
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/shipments");
            req.addHeader("Authorization", "Bearer tok-10");
            filter.doFilter(req, new MockHttpServletResponse(), mock(FilterChain.class));
            assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        }

        verify(userDetailsService, times(1)).loadUserByUsername("dispatch@fleetops.com");
        verify(sessionRepo, times(1)).findByIdAndRevokedFalse("SES-10");
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("CustomerService, WarehouseService, VehicleService, and RouteService prefer aggregate and scalar queries")
    void serviceAggregateAndScalarProjections() {
        CustomerRepository custRepo = mock(CustomerRepository.class);
        ShipmentRepository shipRepo = mock(ShipmentRepository.class);
        CustomerService customerService = new CustomerService(custRepo);
        ReflectionTestUtils.setField(customerService, "shipmentRepository", shipRepo);

        Customer cust = Customer.builder().id("CU-1").name("Acme").build();
        when(custRepo.findAll()).thenReturn(List.of(cust));
        when(shipRepo.countShipmentsByCustomerAndStatus()).thenReturn(List.of(
                new Object[]{"CU-1", ShipmentStatus.DELIVERED, 3L},
                new Object[]{"CU-1", ShipmentStatus.IN_TRANSIT, 2L}
        ));

        List<Customer> customers = customerService.getAll();
        assertEquals(5L, customers.get(0).getShipmentsCount());
        assertEquals(3L, customers.get(0).getCompletedShipments());
        verify(shipRepo, never()).findAll();

        WarehouseRepository whRepo = mock(WarehouseRepository.class);
        WarehouseService whService = new WarehouseService(whRepo);
        ReflectionTestUtils.setField(whService, "shipmentRepository", shipRepo);

        Warehouse wh = Warehouse.builder().id("WH-1").name("Hub").totalCapacityM3(100.0).occupiedCapacityM3(0.0).build();
        when(whRepo.findAll()).thenReturn(List.of(wh));
        when(shipRepo.aggregateActiveLoadByWarehouse()).thenReturn(List.<Object[]>of(
                new Object[]{"WH-1", 4L, 25.5}
        ));
        List<Warehouse> warehouses = whService.getAll();
        assertEquals(4L, warehouses.get(0).getActiveShipmentsCount());
        assertEquals(25.5, warehouses.get(0).getOccupiedCapacityM3());
        assertEquals(74.5, warehouses.get(0).getAvailableCapacityM3());
        verify(shipRepo, never()).findAll();

        VehicleRepository vehRepo = mock(VehicleRepository.class);
        RouteRepository routeRepo = mock(RouteRepository.class);
        VehicleService vehService = new VehicleService(vehRepo, shipRepo, mock(com.fleetops.service.AuditLogService.class));
        ReflectionTestUtils.setField(vehService, "routeRepository", routeRepo);

        when(routeRepo.findDistinctVehicleIdsByStatusIn(any())).thenReturn(Set.of("VH-BUSY"));
        when(vehRepo.findByStatus(VehicleStatus.AVAILABLE)).thenReturn(List.of(
                Vehicle.builder().id("VH-BUSY").registrationNumber("KA01").status(VehicleStatus.AVAILABLE).build(),
                Vehicle.builder().id("VH-FREE").registrationNumber("KA02").status(VehicleStatus.AVAILABLE).build()
        ));
        List<Vehicle> available = vehService.getAvailableVehicles();
        assertEquals(1, available.size());
        assertEquals("VH-FREE", available.get(0).getId());
        verify(routeRepo, never()).findByStatusIn(any());

        DriverRepository drvRepo = mock(DriverRepository.class);
        RouteService routeService = new RouteService(routeRepo, whRepo, drvRepo, vehRepo, null, null, null);
        Route r1 = Route.builder().id("RT-1").driverId("DR-1").vehicleId("VH-FREE").status(RouteStatus.ACTIVE).build();
        when(routeRepo.findAllWithStops()).thenReturn(List.of(r1));
        when(drvRepo.findIdAndNameByIdIn(Set.of("DR-1"))).thenReturn(List.<Object[]>of(new Object[]{"DR-1", "Ravi"}));
        when(vehRepo.findIdAndRegistrationByIdIn(Set.of("VH-FREE"))).thenReturn(List.<Object[]>of(new Object[]{"VH-FREE", "KA02"}));

        List<Route> routes = routeService.getAll(null, null, null);
        assertEquals("Ravi", routes.get(0).getDriverName());
        assertEquals("KA02", routes.get(0).getVehicleRegistrationNumber());
        verify(drvRepo, never()).findAllById(any());
        verify(vehRepo, never()).findAllById(any());
    }
}
