package app.tempest.wms.temporal.workflow;

import java.util.Map;

import app.tempest.wms.temporal.dto.FetchedRatesDTO;
import app.tempest.wms.temporal.dto.ShipmentStateDTO;
import app.tempest.wms.temporal.dto.WaveExecutionRequest;
import app.tempest.wms.temporal.dto.WaveExecutionResult;
import app.tempest.wms.temporal.dto.WaveStatusDTO;
import io.temporal.workflow.QueryMethod;
import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.UpdateMethod;
import io.temporal.workflow.UpdateValidatorMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;

/**
 * Runs one wave (a batch of orders processed together for warehouse efficiency) through fulfillment:
 * <ol>
 * <li>Inventory allocation for every order</li>
 * <li>Pick task creation and completion</li>
 * <li>Packing completion</li>
 * <li>Shipment creation (automatic once packing completes)</li>
 * <li>Human-in-the-loop steps: rate selection (optional), print label, confirm shipped</li>
 * </ol>
 * The workflow waits for human-driven signals (picks completed, packs completed, print label, confirm shipped) and can be cancelled
 * at any point, with compensation.
 */
@WorkflowInterface
public interface WaveExecutionWorkflow {

    /**
     * Executes the wave fulfillment process.
     *
     * @param request the wave execution request, with every order to fulfill
     * @return the result of the wave execution, including shipment details
     */
    @WorkflowMethod
    WaveExecutionResult execute(WaveExecutionRequest request);

    /**
     * Signals that every pick in the wave is complete, which unblocks inventory consumption and packing.
     */
    @SignalMethod
    void allPicksCompleted();

    /**
     * Signals that every pack in the wave is complete, which unblocks shipment creation.
     */
    @SignalMethod
    void allPacksCompleted();

    /**
     * Signals the wave to cancel. This triggers compensation (release inventory, cancel shipments).
     *
     * @param reason the reason for cancellation
     */
    @SignalMethod
    void cancelWave(String reason);

    /**
     * Signals that one order's pick tasks are complete. Used to track per-order progress within the wave.
     *
     * @param orderId the order that has finished picking
     */
    @SignalMethod
    void orderPickCompleted(Long orderId);

    /**
     * Signals that one order's packing is complete. Used to track per-order progress within the wave.
     *
     * @param orderId the order that has finished packing
     */
    @SignalMethod
    void orderPackCompleted(Long orderId);

    /**
     * Selects a rate for a shipment (request-response via Update).
     * <p>
     * This is a synchronous, validated operation: the validator rejects the request if the shipment is unknown or not in CREATED
     * state; the handler persists the rate and returns the updated shipment state. Rate shopping is optional; callers can skip it and
     * use the default carrier.
     *
     * @param shipmentId   the shipment ID
     * @param carrier      the selected carrier
     * @param serviceLevel the selected service level
     * @return the updated shipment state
     */
    @UpdateMethod
    ShipmentStateDTO rateSelected(Long shipmentId, String carrier, String serviceLevel);

    @UpdateValidatorMethod(updateName = "rateSelected")
    void validateRateSelected(Long shipmentId, String carrier, String serviceLevel);

    /**
     * Signals that a shipment's label should be printed. This triggers label generation and updates the shipment status.
     *
     * @param shipmentId the shipment to print a label for
     */
    @SignalMethod
    void printLabel(Long shipmentId);

    /**
     * Signals that a shipment has been confirmed as shipped, which marks it complete.
     *
     * @param shipmentId the shipment that has shipped
     */
    @SignalMethod
    void shipmentConfirmed(Long shipmentId);

    /**
     * Returns the current status of the wave execution.
     *
     * @return the current wave status, including per-order progress
     */
    @QueryMethod
    WaveStatusDTO getWaveStatus();

    /**
     * Returns the step the workflow is currently executing.
     *
     * @return the current step name
     */
    @QueryMethod
    String getCurrentStep();

    /**
     * Returns why the workflow is currently blocked, if it is.
     *
     * @return the blocking reason, or null if not blocked
     */
    @QueryMethod
    String getBlockingReason();

    /**
     * Returns the current state of every shipment in the wave.
     *
     * @return a map of shipment ID to shipment state
     */
    @QueryMethod
    Map<Long, ShipmentStateDTO> getShipmentStates();

    /**
     * Signals the workflow to fetch shipping rates for a shipment, from USPS, UPS and FedEx in parallel. The FedEx call fails 4 times
     * before succeeding on the 5th attempt, to demonstrate Temporal's retries.
     *
     * @param shipmentId the shipment to fetch rates for
     */
    @SignalMethod
    void fetchRates(Long shipmentId);

    /**
     * Returns the fetched rates for a shipment, including the per-carrier fetch status.
     *
     * @param shipmentId the shipment to get rates for
     * @return the fetched rates, with status and rates
     */
    @QueryMethod
    FetchedRatesDTO getFetchedRates(Long shipmentId);
}
