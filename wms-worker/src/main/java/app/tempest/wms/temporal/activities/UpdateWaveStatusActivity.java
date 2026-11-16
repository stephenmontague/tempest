package app.tempest.wms.temporal.activities;

import app.tempest.common.dto.requests.UpdateWaveStatusRequest;
import app.tempest.common.dto.results.UpdateWaveStatusResult;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

/**
 * Keeps the Wave entity's status in the database in step with the workflow. Internal to WMS: called by the wave workflow on the
 * wms-tasks queue.
 */
@ActivityInterface
public interface UpdateWaveStatusActivity {

    /**
     * Updates the wave status in the database.
     *
     * @param request the update request
     * @return the result of the update
     */
    @ActivityMethod
    UpdateWaveStatusResult updateStatus(UpdateWaveStatusRequest request);
}
