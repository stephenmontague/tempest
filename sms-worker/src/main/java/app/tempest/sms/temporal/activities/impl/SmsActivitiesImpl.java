package app.tempest.sms.temporal.activities.impl;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import app.tempest.common.dto.requests.ConfirmShipmentRequest;
import app.tempest.common.dto.requests.CreateShipmentRequest;
import app.tempest.common.dto.requests.GenerateShippingLabelRequest;
import app.tempest.common.dto.requests.SelectRateRequest;
import app.tempest.common.dto.results.ConfirmShipmentResult;
import app.tempest.common.dto.results.CreateShipmentResult;
import app.tempest.common.dto.results.GenerateShippingLabelResult;
import app.tempest.common.dto.results.SelectRateResult;
import app.tempest.sms.entity.Shipment;
import app.tempest.sms.repository.ShipmentRepository;
import app.tempest.sms.temporal.activities.SmsActivities;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Shipment activities, started by the SMS Nexus handler as Standalone Activities. Every method is idempotent, because a
 * retried activity may run again after a partial success.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SmsActivitiesImpl implements SmsActivities {

    private static final String STATUS_CREATED = "CREATED";
    private static final String STATUS_LABEL_GENERATED = "LABEL_GENERATED";
    private static final String STATUS_SHIPPED = "SHIPPED";

    // Simulated labels: real carriers return these, so the demo makes up a carrier-shaped tracking number and a placeholder URL.
    private static final int TRACKING_NUMBER_RANDOM_LENGTH = 12;
    private static final String LABEL_URL_PREFIX = "https://labels.tempest.example.com/shipment/";

    private final ShipmentRepository shipmentRepository;

    @Override
    @Transactional
    public CreateShipmentResult createShipment(CreateShipmentRequest request) {
        log.info(
                "Creating shipment - tenantId: {}, orderId: {}, carrier: {}",
                request.getTenantId(),
                request.getOrderId(),
                request.getCarrier());

        List<Shipment> existingShipments = shipmentRepository.findByTenantIdAndOrderId(request.getTenantId(), request.getOrderId());

        if (!existingShipments.isEmpty()) {
            Shipment existing = existingShipments.get(0);

            log.info("Shipment already exists - shipmentId: {}, orderId: {}", existing.getId(), request.getOrderId());

            return CreateShipmentResult.builder().shipmentId(existing.getId()).status(existing.getStatus()).alreadyExisted(true).build();
        }

        Shipment shipment = Shipment.builder()
                .orderId(request.getOrderId())
                .facilityId(request.getFacilityId())
                .carrier(request.getCarrier())
                .serviceLevel(request.getServiceLevel())
                .status(STATUS_CREATED)
                .build();

        shipment.setTenantId(request.getTenantId());

        Shipment saved = shipmentRepository.save(shipment);

        log.info("Shipment created - shipmentId: {}, orderId: {}", saved.getId(), request.getOrderId());

        return CreateShipmentResult.builder().shipmentId(saved.getId()).status(saved.getStatus()).alreadyExisted(false).build();
    }

    @Override
    @Transactional
    public GenerateShippingLabelResult generateLabel(GenerateShippingLabelRequest request) {
        log.info("Generating shipping label - tenantId: {}, shipmentId: {}", request.getTenantId(), request.getShipmentId());

        Shipment shipment = findShipment(request.getTenantId(), request.getShipmentId());

        boolean labelAlreadyGenerated = shipment.getTrackingNumber() != null && shipment.getLabelUrl() != null;

        if (labelAlreadyGenerated) {
            log.info("Label already exists - shipmentId: {}, trackingNumber: {}", shipment.getId(), shipment.getTrackingNumber());

            return labelResult(shipment);
        }

        String trackingNumber = newTrackingNumber(shipment.getCarrier());

        shipment.setTrackingNumber(trackingNumber);
        shipment.setLabelUrl(labelUrl(shipment.getId()));
        shipment.setStatus(STATUS_LABEL_GENERATED);

        shipmentRepository.save(shipment);

        log.info("Label generated - shipmentId: {}, trackingNumber: {}", shipment.getId(), trackingNumber);

        return labelResult(shipment);
    }

    @Override
    @Transactional
    public ConfirmShipmentResult confirmShipment(ConfirmShipmentRequest request) {
        log.info("Confirming shipment - tenantId: {}, shipmentId: {}", request.getTenantId(), request.getShipmentId());

        Shipment shipment = findShipment(request.getTenantId(), request.getShipmentId());

        if (STATUS_SHIPPED.equals(shipment.getStatus())) {
            log.info("Shipment already confirmed - shipmentId: {}", shipment.getId());

            return ConfirmShipmentResult.builder().success(true).status(STATUS_SHIPPED).build();
        }

        Instant shippedAt = request.getShippedAt() != null ? request.getShippedAt() : Instant.now();

        shipment.setStatus(STATUS_SHIPPED);
        shipment.setShippedAt(shippedAt);

        shipmentRepository.save(shipment);

        log.info("Shipment confirmed - shipmentId: {}, shippedAt: {}", shipment.getId(), shippedAt);

        return ConfirmShipmentResult.builder().success(true).status(STATUS_SHIPPED).build();
    }

    @Override
    @Transactional
    public SelectRateResult selectRate(SelectRateRequest request) {
        log.info(
                "Selecting rate - shipmentId: {}, carrier: {}, serviceLevel: {}",
                request.getShipmentId(),
                request.getCarrier(),
                request.getServiceLevel());

        Shipment shipment = findShipment(request.getTenantId(), request.getShipmentId());

        shipment.setCarrier(request.getCarrier());
        shipment.setServiceLevel(request.getServiceLevel());

        shipmentRepository.save(shipment);

        log.info(
                "Rate selected - shipmentId: {}, carrier: {}, serviceLevel: {}",
                shipment.getId(),
                request.getCarrier(),
                request.getServiceLevel());

        return SelectRateResult.builder()
                .shipmentId(shipment.getId())
                .carrier(request.getCarrier())
                .serviceLevel(request.getServiceLevel())
                .success(true)
                .build();
    }

    private Shipment findShipment(String tenantId, Long shipmentId) {
        return shipmentRepository.findByIdAndTenantId(shipmentId, tenantId)
                .orElseThrow(() -> new IllegalArgumentException("Shipment not found: " + shipmentId));
    }

    /**
     * A tracking number that looks like the carrier's real format: the carrier's prefix followed by random upper-case characters.
     */
    private static String newTrackingNumber(String carrier) {
        String prefix = trackingPrefix(carrier);

        String randomPart = UUID.randomUUID().toString().substring(0, TRACKING_NUMBER_RANDOM_LENGTH).toUpperCase();

        return prefix + randomPart;
    }

    private static String labelUrl(Long shipmentId) {
        return LABEL_URL_PREFIX + shipmentId + "/label.pdf";
    }

    private static String trackingPrefix(String carrier) {
        return switch (carrier.toUpperCase()) {
            case "UPS" -> "1Z";
            case "FEDEX" -> "FX";
            case "USPS" -> "94";
            default -> "TRK";
        };
    }

    private static GenerateShippingLabelResult labelResult(Shipment shipment) {
        return GenerateShippingLabelResult.builder()
                .labelId(shipment.getId())
                .trackingNumber(shipment.getTrackingNumber())
                .labelUrl(shipment.getLabelUrl())
                .build();
    }
}
