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
     * Sets the wave's status in the database.
     *
     * @param request the tenant, wave and new status (a WaveStatus name, matched case-insensitively)
     * @return the wave's status before and after the change
     */
    @ActivityMethod
    UpdateWaveStatusResult updateStatus(UpdateWaveStatusRequest request);
}
