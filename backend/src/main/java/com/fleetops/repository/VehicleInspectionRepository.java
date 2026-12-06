package com.fleetops.repository;

import com.fleetops.model.VehicleInspection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VehicleInspectionRepository extends JpaRepository<VehicleInspection, String> {
    List<VehicleInspection> findByDriverIdOrderByInspectedAtDesc(String driverId);
    List<VehicleInspection> findByRouteIdOrderByInspectedAtDesc(String routeId);
    List<VehicleInspection> findByVehicleIdOrderByInspectedAtDesc(String vehicleId);
}
