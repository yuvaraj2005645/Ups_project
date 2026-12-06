package com.fleetops.repository;
import com.fleetops.model.Delivery;
import com.fleetops.model.DeliveryStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DeliveryRepository extends JpaRepository<Delivery, String> {
    List<Delivery> findByDriverId(String driverId);
    Optional<Delivery> findByShipmentId(String shipmentId);
    List<Delivery> findByShipmentIdIn(Collection<String> shipmentIds);
    List<Delivery> findByStatus(DeliveryStatus status);
}
