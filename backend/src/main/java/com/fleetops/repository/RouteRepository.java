package com.fleetops.repository;

import com.fleetops.model.Route;
import com.fleetops.model.RouteStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface RouteRepository extends JpaRepository<Route, String> {
    List<Route> findByDriverId(String driverId);
    List<Route> findByVehicleId(String vehicleId);
    List<Route> findByStatusIn(Collection<RouteStatus> statuses);
}
