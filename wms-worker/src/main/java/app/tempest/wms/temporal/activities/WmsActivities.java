package app.tempest.wms.temporal.activities;

import app.tempest.common.dto.requests.CreatePickWaveRequest;
import app.tempest.common.dto.results.CreatePickWaveResult;
import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;

/**
 * Warehouse execution activities. Internal to WMS: called by the wave workflow on the wms-tasks queue.
 */
@ActivityInterface
public interface WmsActivities {

    @ActivityMethod
    CreatePickWaveResult createPickWave(CreatePickWaveRequest request);
}
