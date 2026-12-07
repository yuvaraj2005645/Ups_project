package com.fleetops.service;

import com.fleetops.dto.CreateWarehouseRequest;
import com.fleetops.dto.UpdateWarehouseRequest;
import com.fleetops.exception.ResourceNotFoundException;
import com.fleetops.model.Shipment;
import com.fleetops.model.ShipmentStatus;
import com.fleetops.model.Warehouse;
import com.fleetops.model.WarehouseStatus;
import com.fleetops.repository.ShipmentRepository;
import com.fleetops.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class WarehouseService {

    private final WarehouseRepository repository;

    @Autowired(required = false)
    private ShipmentRepository shipmentRepository;

    public List<Warehouse> getAll() {
        List<Warehouse> list = repository.findAll();
        if (shipmentRepository != null && !list.isEmpty()) {
            Map<String, List<Shipment>> byWarehouse = shipmentRepository.findAll().stream()
                    .filter(s -> s.getWarehouseId() != null)
                    .collect(Collectors.groupingBy(Shipment::getWarehouseId));
            for (Warehouse w : list) {
                enrichWarehouseMetrics(w, byWarehouse.getOrDefault(w.getId(), List.of()));
            }
        } else {
            for (Warehouse w : list) {
                w.setAvailableCapacityM3(Math.max(0.0, w.getTotalCapacityM3() - w.getOccupiedCapacityM3()));
            }
        }
        return list;
    }

    public Warehouse getById(String id) {
        Warehouse w = repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Warehouse not found with ID: " + id));
        if (shipmentRepository != null) {
            List<Shipment> whShipments = shipmentRepository.findByWarehouseId(id);
            enrichWarehouseMetrics(w, whShipments);
        } else {
            w.setAvailableCapacityM3(Math.max(0.0, w.getTotalCapacityM3() - w.getOccupiedCapacityM3()));
        }
        return w;
    }

    private void enrichWarehouseMetrics(Warehouse w, List<Shipment> whShipments) {
        long activeCount = whShipments.stream()
                .filter(s -> s.getStatus() != ShipmentStatus.DELIVERED && s.getStatus() != ShipmentStatus.CANCELLED)
                .count();
        double activeVolume = whShipments.stream()
                .filter(s -> s.getStatus() != ShipmentStatus.DELIVERED && s.getStatus() != ShipmentStatus.CANCELLED)
                .mapToDouble(Shipment::getVolumeM3)
                .sum();
        double effectiveOccupied = w.getOccupiedCapacityM3() > 0 ? w.getOccupiedCapacityM3() : Math.round(activeVolume * 10.0) / 10.0;
        w.setOccupiedCapacityM3(Math.min(w.getTotalCapacityM3(), effectiveOccupied));
        w.setAvailableCapacityM3(Math.max(0.0, Math.round((w.getTotalCapacityM3() - w.getOccupiedCapacityM3()) * 10.0) / 10.0));
        w.setActiveShipmentsCount(activeCount);
    }

    public Warehouse create(CreateWarehouseRequest request) {
        Warehouse warehouse = Warehouse.builder()
                .id("WH-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .name(request.getName())
                .address(request.getAddress())
                .city(request.getCity())
                .state(request.getState())
                .lat(request.getLat())
                .lng(request.getLng())
                .managerName(request.getManagerName())
                .phone(request.getPhone())
                .totalCapacityM3(request.getTotalCapacityM3())
                .occupiedCapacityM3(request.getOccupiedCapacityM3())
                .status(request.getStatus() != null ? request.getStatus() : WarehouseStatus.ACTIVE)
                .createdAt(LocalDateTime.now())
                .build();
        return repository.save(warehouse);
    }

    public Warehouse update(String id, UpdateWarehouseRequest request) {
        Warehouse warehouse = getById(id);

        if (request.getName() != null) warehouse.setName(request.getName());
        if (request.getAddress() != null) warehouse.setAddress(request.getAddress());
        if (request.getCity() != null) warehouse.setCity(request.getCity());
        if (request.getState() != null) warehouse.setState(request.getState());
        if (request.getLat() != null) warehouse.setLat(request.getLat());
        if (request.getLng() != null) warehouse.setLng(request.getLng());
        if (request.getManagerName() != null) warehouse.setManagerName(request.getManagerName());
        if (request.getPhone() != null) warehouse.setPhone(request.getPhone());
        if (request.getTotalCapacityM3() != null) warehouse.setTotalCapacityM3(request.getTotalCapacityM3());
        if (request.getOccupiedCapacityM3() != null) warehouse.setOccupiedCapacityM3(request.getOccupiedCapacityM3());
        if (request.getStatus() != null) warehouse.setStatus(request.getStatus());

        return repository.save(warehouse);
    }

    public void updateStorage(String id, double volumeDeltaM3) {
        Warehouse warehouse = getById(id);
        double newOccupied = Math.max(0, warehouse.getOccupiedCapacityM3() + volumeDeltaM3);
        warehouse.setOccupiedCapacityM3(Math.min(warehouse.getTotalCapacityM3(), newOccupied));
        repository.save(warehouse);
    }

    public void delete(String id) {
        if (!repository.existsById(id)) throw new ResourceNotFoundException("Warehouse not found with ID: " + id);
        repository.deleteById(id);
    }
}
