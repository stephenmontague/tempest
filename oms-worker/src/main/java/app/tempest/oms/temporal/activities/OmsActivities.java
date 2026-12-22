package app.tempest.oms.temporal.activities;

import app.tempest.oms.temporal.nexus.contract.MarkOrderReservedRequest;
import app.tempest.oms.temporal.nexus.contract.MarkOrderReservedResult;
import app.tempest.oms.temporal.nexus.contract.MarkOrderShippedRequest;
import app.tempest.oms.temporal.nexus.contract.MarkOrderShippedResult;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

/**
 * Order status activities. Internal to OMS: other services reach them only through the OMS Nexus service, whose handler starts
 * each one as a Standalone Activity on the oms-tasks queue.
 */
@ActivityInterface
public interface OmsActivities {

    @ActivityMethod
    MarkOrderReservedResult markOrderReserved(MarkOrderReservedRequest request);

    @ActivityMethod
    MarkOrderShippedResult markOrderShipped(MarkOrderShippedRequest request);
}
