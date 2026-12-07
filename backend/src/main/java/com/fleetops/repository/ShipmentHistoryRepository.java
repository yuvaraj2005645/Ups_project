package com.fleetops.repository;
import com.fleetops.model.ShipmentHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ShipmentHistoryRepository extends JpaRepository<ShipmentHistory, String> {
    List<ShipmentHistory> findByShipmentIdOrderByTimestampDesc(String shipmentId);
}
