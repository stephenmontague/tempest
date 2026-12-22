package app.tempest.wms.temporal.activities.impl;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import app.tempest.common.dto.requests.CreatePickWaveRequest;
import app.tempest.common.dto.results.CreatePickWaveResult;
import app.tempest.wms.temporal.activities.WmsActivities;
import lombok.extern.slf4j.Slf4j;

/**
 * Warehouse execution activities. Called directly by the wave workflow on the wms-tasks queue. createPickWave is a stub for now: it
 * invents pick task IDs instead of creating PickTask records.
 */
@Slf4j
@Component
public class WmsActivitiesImpl implements WmsActivities {

    @Override
    public CreatePickWaveResult createPickWave(CreatePickWaveRequest request) {
        int itemCount = request.getItems() != null ? request.getItems().size() : 0;

        log.info(
                "Creating pick tasks for wave - waveId: {}, facilityId: {}, strategy: {}, items: {}",
                request.getWaveId(),
                request.getFacilityId(),
                request.getStrategy(),
                itemCount);

        // TODO: Implement the real wave creation logic:
        //   1. If pick tasks for this waveId already exist (idempotency), return their IDs.
        //   2. Validate that the facility exists and is active.
        //   3. Create PickTask entities for each item, grouped by orderId.
        //   4. Return the pick task details.

        // Stub IDs: the current time plus the item's position, so each call hands out a different block of IDs.
        Long firstPickTaskId = System.currentTimeMillis();
        List<Long> pickTaskIds = new ArrayList<>();

        for (int itemIndex = 0; itemIndex < itemCount; itemIndex++) {
            pickTaskIds.add(firstPickTaskId + itemIndex);
        }

        log.info("Pick tasks created for wave {} - pickTasks: {}", request.getWaveId(), pickTaskIds.size());

        return CreatePickWaveResult.builder()
                .waveId(request.getWaveId())
                .status("CREATED")
                .pickTaskIds(pickTaskIds)
                .alreadyExisted(false)
                .build();
    }
}
