package app.tempest.ims.temporal.activities;

import app.tempest.ims.temporal.nexus.contract.AllocateInventoryRequest;
import app.tempest.ims.temporal.nexus.contract.AllocateInventoryResult;
import app.tempest.ims.temporal.nexus.contract.ConsumeInventoryRequest;
import app.tempest.ims.temporal.nexus.contract.ConsumeInventoryResult;
import app.tempest.ims.temporal.nexus.contract.ReleaseInventoryRequest;
import app.tempest.ims.temporal.nexus.contract.ReleaseInventoryResult;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

/**
 * Inventory activities. Internal to IMS: other services reach them only through the IMS Nexus service, whose handler starts
 * each one as a Standalone Activity on the ims-tasks queue.
 */
@ActivityInterface
public interface ImsActivities {

    @ActivityMethod
    AllocateInventoryResult allocate(AllocateInventoryRequest request);

    @ActivityMethod
    ReleaseInventoryResult releaseInventory(ReleaseInventoryRequest request);

    @ActivityMethod
    ConsumeInventoryResult consumeInventory(ConsumeInventoryRequest request);
}
