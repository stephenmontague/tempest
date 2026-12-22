package app.tempest.wms.temporal.dto;

import java.util.List;

import app.tempest.wms.temporal.dto.PickItemDTO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request to create pick tasks for a wave. A wave can contain items from multiple orders, and each PickItemDTO includes its orderId for
 * tracking.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreatePickWaveRequest {
    private Long waveId;
    private Long facilityId;
    private String strategy;
    private List<PickItemDTO> items;
}
