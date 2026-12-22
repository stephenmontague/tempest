package app.tempest.wms.temporal.activities;

import app.tempest.wms.temporal.dto.CreatePickWaveRequest;
import app.tempest.wms.temporal.dto.CreatePickWaveResult;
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
