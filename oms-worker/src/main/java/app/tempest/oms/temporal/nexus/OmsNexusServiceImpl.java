package app.tempest.oms.temporal.nexus;

import app.tempest.common.dto.requests.MarkOrderReservedRequest;
import app.tempest.common.dto.requests.MarkOrderShippedRequest;
import app.tempest.common.dto.results.MarkOrderReservedResult;
import app.tempest.common.dto.results.MarkOrderShippedResult;
import app.tempest.common.nexus.OmsNexusService;
import app.tempest.oms.temporal.activities.OmsActivities;
import app.tempest.temporal.nexus.ActivityStartOptions;
import io.nexusrpc.handler.ServiceImpl;
import io.temporal.client.StartActivityOptions;
import io.temporal.nexus.TemporalNexusClient;
import io.temporal.nexus.TemporalOperation;
import io.temporal.nexus.TemporalOperationResult;
import io.temporal.nexus.TemporalOperationStartContext;

/**
 * Handles the OMS Nexus service. Each operation is backed by a Standalone Activity on oms-tasks and completes when the activity
 * returns.
 */
@ServiceImpl(service = OmsNexusService.class)
public class OmsNexusServiceImpl {

    @TemporalOperation
    public TemporalOperationResult<MarkOrderReservedResult> markOrderReserved(
            TemporalOperationStartContext context,
            TemporalNexusClient client,
            MarkOrderReservedRequest request) {
        StartActivityOptions options = ActivityStartOptions.forRequest("oms-mark-reserved", context);

        return client.startActivity(OmsActivities.class, OmsActivities::markOrderReserved, request, options);
    }

    @TemporalOperation
    public TemporalOperationResult<MarkOrderShippedResult> markOrderShipped(
            TemporalOperationStartContext context,
            TemporalNexusClient client,
            MarkOrderShippedRequest request) {
        StartActivityOptions options = ActivityStartOptions.forRequest("oms-mark-shipped", context);

        return client.startActivity(OmsActivities.class, OmsActivities::markOrderShipped, request, options);
    }
}
