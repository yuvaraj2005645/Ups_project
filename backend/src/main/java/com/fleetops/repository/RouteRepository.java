package com.fleetops.repository;

import com.fleetops.model.Route;
import com.fleetops.model.RouteStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface RouteRepository extends JpaRepository<Route, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Route r WHERE r.id = :id")
    Optional<Route> findByIdWithLock(@Param("id") String id);

    @Query("SELECT DISTINCT r FROM Route r LEFT JOIN FETCH r.stops")
    List<Route> findAllWithStops();

    @Query("SELECT DISTINCT r.vehicleId FROM Route r WHERE r.vehicleId IS NOT NULL AND r.status IN :statuses")
    Set<String> findDistinctVehicleIdsByStatusIn(@Param("statuses") Collection<RouteStatus> statuses);

    List<Route> findByDriverId(String driverId);
    List<Route> findByVehicleId(String vehicleId);
    List<Route> findByStatusIn(Collection<RouteStatus> statuses);
    boolean existsByNameIgnoreCaseAndStatusIn(String name, Collection<RouteStatus> statuses);
    boolean existsByNameIgnoreCaseAndStatusInAndIdNot(String name, Collection<RouteStatus> statuses, String id);
}
