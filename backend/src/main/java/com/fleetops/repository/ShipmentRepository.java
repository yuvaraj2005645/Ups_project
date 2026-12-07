package com.fleetops.repository;

import com.fleetops.model.Shipment;
import com.fleetops.model.ShipmentPriority;
import com.fleetops.model.ShipmentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ShipmentRepository extends JpaRepository<Shipment, String>, JpaSpecificationExecutor<Shipment> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Shipment s WHERE s.id = :id")
    Optional<Shipment> findByIdWithLock(@Param("id") String id);

    List<Shipment> findByStatus(ShipmentStatus status);
    List<Shipment> findByDriverId(String driverId);
    List<Shipment> findByVehicleId(String vehicleId);
    List<Shipment> findByCustomerId(String customerId);
    List<Shipment> findByWarehouseId(String warehouseId);
    List<Shipment> findByPriority(ShipmentPriority priority);
}
