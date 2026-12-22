package app.tempest.ims.temporal.nexus;

import app.tempest.ims.temporal.activities.ImsActivities;
import app.tempest.ims.temporal.nexus.contract.AllocateInventoryRequest;
import app.tempest.ims.temporal.nexus.contract.AllocateInventoryResult;
import app.tempest.ims.temporal.nexus.contract.ConsumeInventoryRequest;
import app.tempest.ims.temporal.nexus.contract.ConsumeInventoryResult;
import app.tempest.ims.temporal.nexus.contract.ImsNexusService;
import app.tempest.ims.temporal.nexus.contract.ReleaseInventoryRequest;
import app.tempest.ims.temporal.nexus.contract.ReleaseInventoryResult;
import app.tempest.temporal.nexus.ActivityStartOptions;
import io.nexusrpc.handler.ServiceImpl;
import io.temporal.client.StartActivityOptions;
import io.temporal.nexus.TemporalNexusClient;
import io.temporal.nexus.TemporalOperation;
import io.temporal.nexus.TemporalOperationResult;
import io.temporal.nexus.TemporalOperationStartContext;

/**
 * Handles the IMS Nexus service. Each operation is one durable step, so it is
 * backed by a Standalone Activity rather than a
 * workflow: the operation starts the activity on ims-tasks and completes when
 * the activity returns.
 */
@ServiceImpl(service = ImsNexusService.class)
public class ImsNexusServiceImpl {

    @TemporalOperation
    public TemporalOperationResult<AllocateInventoryResult> allocate(
            TemporalOperationStartContext context,
            TemporalNexusClient client,
            AllocateInventoryRequest request) {
        StartActivityOptions options = ActivityStartOptions.forRequest("ims-allocate", context);

        return client.startActivity(ImsActivities.class, ImsActivities::allocate, request, options);
    }

    @TemporalOperation
    public TemporalOperationResult<ReleaseInventoryResult> releaseInventory(
            TemporalOperationStartContext context,
            TemporalNexusClient client,
            ReleaseInventoryRequest request) {
        StartActivityOptions options = ActivityStartOptions.forRequest("ims-release", context);

        return client.startActivity(ImsActivities.class, ImsActivities::releaseInventory, request, options);
    }

    @TemporalOperation
    public TemporalOperationResult<ConsumeInventoryResult> consumeInventory(
            TemporalOperationStartContext context,
            TemporalNexusClient client,
            ConsumeInventoryRequest request) {
        StartActivityOptions options = ActivityStartOptions.forRequest("ims-consume", context);

        return client.startActivity(ImsActivities.class, ImsActivities::consumeInventory, request, options);
    }
}
