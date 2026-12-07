package com.fleetops.repository;

import com.fleetops.model.TripLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TripLogRepository extends JpaRepository<TripLog, String> {
    List<TripLog> findByDriverIdOrderByLoggedAtDesc(String driverId);
    List<TripLog> findByRouteIdOrderByLoggedAtDesc(String routeId);
}
