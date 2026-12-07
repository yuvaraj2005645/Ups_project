package com.fleetops.service;

import com.fleetops.dto.ProofOfDeliveryRequest;
import com.fleetops.exception.BusinessRuleException;
import com.fleetops.model.*;
import com.fleetops.repository.DeliveryRepository;
import com.fleetops.repository.DriverRepository;
import com.fleetops.repository.ShipmentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class DeliveryServiceTest {

    @Mock
    private DeliveryRepository deliveryRepository;

    @Mock
    private ShipmentRepository shipmentRepository;

    @Mock
    private DriverRepository driverRepository;

    @Mock
    private ShipmentService shipmentService;

    @Mock
    private DriverService driverService;

    @Mock
    private VehicleService vehicleService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private DeliveryService deliveryService;

    private Delivery delivery;
    private Shipment shipment;

    @BeforeEach
    void setUp() {
        delivery = Delivery.builder()
                .id("DL-001")
                .shipmentId("SH-1001")
                .driverId("DR-001")
                .vehicleId("VH-001")
                .status(DeliveryStatus.OUT_FOR_DELIVERY)
                .build();

        shipment = Shipment.builder()
                .id("SH-1001")
                .weightKg(50.0)
                .volumeM3(0.5)
                .status(ShipmentStatus.OUT_FOR_DELIVERY)
                .build();
    }

    @Test
    @DisplayName("SubmitProof should mark delivered, update shipment, release vehicle and driver")
    void submitProofSuccess() {
        when(deliveryRepository.findById("DL-001")).thenReturn(Optional.of(delivery));
        when(shipmentRepository.findById("SH-1001")).thenReturn(Optional.of(shipment));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Driver driver = Driver.builder().id("DR-001").totalDeliveries(10).successfulDeliveries(9).build();
        when(driverRepository.findById("DR-001")).thenReturn(Optional.of(driver));

        ProofOfDeliveryRequest req = ProofOfDeliveryRequest.builder()
                .receiverName("John Doe")
                .receiverPhone("9876543210")
                .receiverRelationship("Self")
                .proofPhotoBase64("data:image/png;base64,sample")
                .signatureBase64("data:image/png;base64,sig")
                .remarks("Delivered at doorstep")
                .build();

        Delivery result = deliveryService.submitProof("DL-001", req);

        assertNotNull(result);
        assertEquals(DeliveryStatus.DELIVERED, result.getStatus());
        assertEquals("John Doe", result.getReceiverName());
        assertNotNull(result.getDeliveryDate());

        verify(shipmentService).updateStatus(eq("SH-1001"), eq(ShipmentStatus.DELIVERED), any(), eq("DRIVER"));
        verify(vehicleService).releaseShipment("VH-001", 50.0, 0.5);
        verify(driverService).release("DR-001", "SH-1001");
        verify(driverRepository).save(driver);
        assertEquals(11, driver.getTotalDeliveries());
        assertEquals(10, driver.getSuccessfulDeliveries());
    }

    @Test
    @DisplayName("SubmitProof should fail if shipment is not out for delivery")
    void submitProofNotOutForDelivery() {
        delivery.setStatus(DeliveryStatus.SCHEDULED);
        shipment.setStatus(ShipmentStatus.PENDING);

        when(deliveryRepository.findById("DL-001")).thenReturn(Optional.of(delivery));
        when(shipmentRepository.findById("SH-1001")).thenReturn(Optional.of(shipment));

        ProofOfDeliveryRequest req = ProofOfDeliveryRequest.builder().receiverName("John").build();

        assertThrows(BusinessRuleException.class, () -> deliveryService.submitProof("DL-001", req));
        verify(deliveryRepository, never()).save(any());
    }

    @Test
    @DisplayName("UpdateStatus to DELIVERED transitions shipment BEFORE setting delivery DELIVERED so vehicle/driver release is not skipped")
    void updateStatusDeliveredUpdatesShipmentFirstAndSyncsDriverMetrics() {
        Driver driver = Driver.builder().id("DR-001").totalDeliveries(5).successfulDeliveries(4).build();
        when(deliveryRepository.findById("DL-001")).thenReturn(Optional.of(delivery));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(inv -> inv.getArgument(0));
        when(driverRepository.findById("DR-001")).thenReturn(Optional.of(driver));
        when(shipmentService.updateStatus(eq("SH-1001"), eq(ShipmentStatus.DELIVERED), any(), any()))
                .thenAnswer(inv -> {
                    assertEquals(DeliveryStatus.OUT_FOR_DELIVERY, delivery.getStatus(),
                            "Delivery must still be OUT_FOR_DELIVERY during ShipmentService release check");
                    return shipment;
                });

        Delivery saved = deliveryService.updateStatus("DL-001", DeliveryStatus.DELIVERED, "Handed over", null);

        assertEquals(DeliveryStatus.DELIVERED, saved.getStatus());
        assertNotNull(saved.getDeliveryDate());
        assertEquals(6, driver.getTotalDeliveries());
        assertEquals(5, driver.getSuccessfulDeliveries());
    }

    @Test
    @DisplayName("SubmitProof rejects SVG XSS data URIs")
    void submitProofRejectsSvgDataUri() {
        when(deliveryRepository.findById("DL-001")).thenReturn(Optional.of(delivery));
        when(shipmentRepository.findById("SH-1001")).thenReturn(Optional.of(shipment));

        ProofOfDeliveryRequest req = ProofOfDeliveryRequest.builder()
                .receiverName("John")
                .proofPhotoBase64("data:image/svg+xml;base64,PHN2Zy8+")
                .signatureBase64("data:image/png;base64,sig")
                .build();

        assertThrows(BusinessRuleException.class, () -> deliveryService.submitProof("DL-001", req));
        verify(deliveryRepository, never()).save(any());
    }
}
