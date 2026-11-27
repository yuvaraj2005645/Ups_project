package com.fleetops.repository;
import com.fleetops.model.Shipment;
import com.fleetops.model.ShipmentStatus;
import com.fleetops.model.ShipmentPriority;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ShipmentRepository extends JpaRepository<Shipment, String> {
    List<Shipment> findByStatus(ShipmentStatus status);
    List<Shipment> findByDriverId(String driverId);
    List<Shipment> findByVehicleId(String vehicleId);
    List<Shipment> findByCustomerId(String customerId);
    List<Shipment> findByPriority(ShipmentPriority priority);
}
