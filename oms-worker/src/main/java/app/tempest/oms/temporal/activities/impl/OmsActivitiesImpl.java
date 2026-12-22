package app.tempest.oms.temporal.activities.impl;

import org.springframework.stereotype.Component;

import app.tempest.common.dto.requests.MarkOrderReservedRequest;
import app.tempest.common.dto.requests.MarkOrderShippedRequest;
import app.tempest.common.dto.results.MarkOrderReservedResult;
import app.tempest.common.dto.results.MarkOrderShippedResult;
import app.tempest.oms.temporal.activities.OmsActivities;
import app.tempest.oms.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * OMS order-status activities. Internal to OMS: the OMS Nexus handler (OmsNexusServiceImpl) starts each one as a Standalone Activity
 * on the oms-tasks queue.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OmsActivitiesImpl implements OmsActivities {

    // An order moves AWAITING_WAVE -> RESERVED (inventory allocated) -> SHIPPED (carrier confirmed).
    private static final String STATUS_AWAITING_WAVE = "AWAITING_WAVE";
    private static final String STATUS_RESERVED = "RESERVED";
    private static final String STATUS_SHIPPED = "SHIPPED";

    private final OrderService orderService;

    @Override
    public MarkOrderReservedResult markOrderReserved(MarkOrderReservedRequest request) {
        log.info("Marking order as RESERVED - orderId: {}, reservationId: {}", request.getOrderId(), request.getReservationId());

        orderService.updateOrderStatus(request.getOrderId(), STATUS_RESERVED);

        log.info("Order marked as RESERVED - orderId: {}", request.getOrderId());

        return MarkOrderReservedResult.builder().success(true).previousStatus(STATUS_AWAITING_WAVE).currentStatus(STATUS_RESERVED).build();
    }

    @Override
    public MarkOrderShippedResult markOrderShipped(MarkOrderShippedRequest request) {
        log.info(
                "Marking order as SHIPPED - orderId: {}, shipmentId: {}, trackingNumber: {}",
                request.getOrderId(),
                request.getShipmentId(),
                request.getTrackingNumber());

        orderService.updateOrderStatus(request.getOrderId(), STATUS_SHIPPED);

        log.info("Order marked as SHIPPED - orderId: {}", request.getOrderId());

        return MarkOrderShippedResult.builder().success(true).previousStatus(STATUS_RESERVED).currentStatus(STATUS_SHIPPED).build();
    }
}
