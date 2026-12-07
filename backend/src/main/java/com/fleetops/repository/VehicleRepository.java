package com.fleetops.repository;

import com.fleetops.model.Vehicle;
import com.fleetops.model.VehicleStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface VehicleRepository extends JpaRepository<Vehicle, String> {
    boolean existsByRegistrationNumberIgnoreCase(String registrationNumber);
    List<Vehicle> findByStatus(VehicleStatus status);

    @Query("SELECT v.id, v.registrationNumber FROM Vehicle v WHERE v.id IN :ids")
    List<Object[]> findIdAndRegistrationByIdIn(@Param("ids") Collection<String> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Vehicle v WHERE v.id = :id")
    Optional<Vehicle> findByIdWithLock(@Param("id") String id);
}
