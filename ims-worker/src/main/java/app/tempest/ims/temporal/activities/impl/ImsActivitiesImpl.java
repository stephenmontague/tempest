package app.tempest.ims.temporal.activities.impl;

import org.springframework.stereotype.Component;

import app.tempest.ims.temporal.activities.ImsActivities;
import app.tempest.ims.temporal.nexus.contract.AllocateInventoryRequest;
import app.tempest.ims.temporal.nexus.contract.AllocateInventoryResult;
import app.tempest.ims.temporal.nexus.contract.ConsumeInventoryRequest;
import app.tempest.ims.temporal.nexus.contract.ConsumeInventoryResult;
import app.tempest.ims.temporal.nexus.contract.ReleaseInventoryRequest;
import app.tempest.ims.temporal.nexus.contract.ReleaseInventoryResult;
import lombok.extern.slf4j.Slf4j;

/**
 * IMS inventory activities. Internal to IMS: the IMS Nexus handler (ImsNexusServiceImpl) starts each one as a Standalone Activity on
 * the ims-tasks queue. All three are stubs for now; they log the request and report success without touching inventory.
 */
@Slf4j
@Component
public class ImsActivitiesImpl implements ImsActivities {

    /** These activities are stubs that always succeed, so every result reports success. */
    private static final boolean SUCCEEDED = true;

    @Override
    public AllocateInventoryResult allocate(AllocateInventoryRequest request) {
        // TODO: Implement the real reservation logic:
        //   1. If the SKU is a KIT, expand its BOM.
        //   2. Check availability.
        //   3. Create an InventoryReservation record.
        //   4. Increment reservedQuantity on InventoryBalance.

        String reservationId = "reservation-" + request.getOrderId() + "-" + request.getSku();

        log.info("Allocation {} of {} for order {}", request.getQuantity(), request.getSku(), request.getOrderId());

        return new AllocateInventoryResult(
                reservationId,
                SUCCEEDED,
                request.getSku(),
                request.getQuantity(),
                null); // errorMessage
    }

    @Override
    public ReleaseInventoryResult releaseInventory(ReleaseInventoryRequest request) {
        // TODO: Implement the real release logic:
        //   1. Find the reservation by ID.
        //   2. Decrement reservedQuantity on InventoryBalance.
        //   3. Mark the reservation RELEASED.

        log.info(
                "Releasing reservation {} for order {}, reason: {}",
                request.getReservationId(),
                request.getOrderId(),
                request.getReason());

        return new ReleaseInventoryResult(SUCCEEDED, request.getReservationId());
    }

    @Override
    public ConsumeInventoryResult consumeInventory(ConsumeInventoryRequest request) {
        // TODO: Implement the real consumption logic:
        //   1. Validate that the reservation exists.
        //   2. Decrement availableQuantity on InventoryBalance.
        //   3. Decrement reservedQuantity on InventoryBalance.
        //   4. Mark the reservation CONSUMED.

        log.info(
                "Consuming {} of {} for order {}, reservation {}",
                request.getQuantity(),
                request.getSku(),
                request.getOrderId(),
                request.getReservationId());

        return new ConsumeInventoryResult(SUCCEEDED, request.getSku(), request.getQuantity());
    }
}
