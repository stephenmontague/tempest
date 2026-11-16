package app.tempest.oms.temporal.activities;

import app.tempest.common.dto.requests.MarkOrderReservedRequest;
import app.tempest.common.dto.requests.MarkOrderShippedRequest;
import app.tempest.common.dto.results.MarkOrderReservedResult;
import app.tempest.common.dto.results.MarkOrderShippedResult;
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
