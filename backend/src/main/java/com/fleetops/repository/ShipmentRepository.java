package com.fleetops.repository;

import com.fleetops.model.Shipment;
import com.fleetops.model.ShipmentPriority;
import com.fleetops.model.ShipmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;

public interface ShipmentRepository extends JpaRepository<Shipment, String>, JpaSpecificationExecutor<Shipment> {
    List<Shipment> findByStatus(ShipmentStatus status);
    List<Shipment> findByDriverId(String driverId);
    List<Shipment> findByVehicleId(String vehicleId);
    List<Shipment> findByCustomerId(String customerId);
    List<Shipment> findByWarehouseId(String warehouseId);
    List<Shipment> findByPriority(ShipmentPriority priority);
}
