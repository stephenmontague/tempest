package app.tempest.wms.temporal.workflow.impl;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import app.tempest.common.dto.CarrierRateDTO;
import app.tempest.common.dto.FetchedRatesDTO;
import app.tempest.common.dto.OrderLineDTO;
import app.tempest.common.dto.PickItemDTO;
import app.tempest.common.dto.ShipmentStateDTO;
import app.tempest.common.dto.WaveOrderDTO;
import app.tempest.common.dto.WaveStatusDTO;
import app.tempest.common.dto.requests.AllocateInventoryRequest;
import app.tempest.common.dto.requests.ConfirmShipmentRequest;
import app.tempest.common.dto.requests.ConsumeInventoryRequest;
import app.tempest.common.dto.requests.CreatePickWaveRequest;
import app.tempest.common.dto.requests.CreateShipmentRequest;
import app.tempest.common.dto.requests.FetchRatesRequest;
import app.tempest.common.dto.requests.GenerateShippingLabelRequest;
import app.tempest.common.dto.requests.MarkOrderReservedRequest;
import app.tempest.common.dto.requests.MarkOrderShippedRequest;
import app.tempest.common.dto.requests.ReleaseInventoryRequest;
import app.tempest.common.dto.requests.SelectRateRequest;
import app.tempest.common.dto.requests.UpdateWaveStatusRequest;
import app.tempest.common.dto.requests.WaveExecutionRequest;
import app.tempest.common.dto.results.AllocateInventoryResult;
import app.tempest.common.dto.results.CreateShipmentResult;
import app.tempest.common.dto.results.FetchRatesResult;
import app.tempest.common.dto.results.GenerateShippingLabelResult;
import app.tempest.common.dto.results.OrderShipmentResult;
import app.tempest.common.dto.results.WaveExecutionResult;
import app.tempest.common.nexus.ImsNexusService;
import app.tempest.common.nexus.OmsNexusService;
import app.tempest.common.nexus.SmsNexusService;
import app.tempest.wms.temporal.activities.UpdateWaveStatusActivity;
import app.tempest.wms.temporal.activities.WmsActivities;
import app.tempest.wms.temporal.workflow.WaveExecutionWorkflow;
import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.NexusOperationHandle;
import io.temporal.workflow.NexusOperationOptions;
import io.temporal.workflow.NexusServiceOptions;
import io.temporal.workflow.Workflow;

/**
 * Runs one pick wave from allocation to shipment, waiting on people (pickers, packers, shippers) at each hand-off.
 *
 * <ol>
 *   <li>Allocate inventory for every order (IMS).</li>
 *   <li>Mark the allocated orders RESERVED (OMS).</li>
 *   <li>Create pick tasks for the wave (WMS).</li>
 *   <li>Wait for the allPicksCompleted signal.</li>
 *   <li>Consume the picked inventory (IMS).</li>
 *   <li>Wait for the allPacksCompleted signal.</li>
 *   <li>Create a shipment per order (SMS).</li>
 *   <li>Ship: AUTO_SHIP labels and confirms everything; otherwise wait for people to fetch rates, print labels and confirm.</li>
 *   <li>Mark the wave COMPLETED (WMS).</li>
 * </ol>
 *
 * <p>IMS, OMS and SMS are other services in other namespaces, called through Nexus. The workflow only knows their service
 * contracts; the worker maps each contract to its endpoint. A cancelWave signal at any wait releases the allocated inventory.
 */
public class WaveExecutionWorkflowImpl implements WaveExecutionWorkflow {

    /** Long enough to kill a service's worker during a demo and bring it back without failing the wave. */
    private static final Duration NEXUS_OPERATION_TIMEOUT = Duration.ofHours(1);

    private static final NexusServiceOptions NEXUS_OPTIONS = NexusServiceOptions.newBuilder()
            .setOperationOptions(NexusOperationOptions.newBuilder()
                    .setScheduleToCloseTimeout(NEXUS_OPERATION_TIMEOUT)
                    .build())
            .build();

    private static final ActivityOptions WMS_ACTIVITY_OPTIONS = ActivityOptions.newBuilder()
            .setStartToCloseTimeout(Duration.ofSeconds(30))
            .setRetryOptions(RetryOptions.newBuilder()
                    .setMaximumAttempts(5)
                    .setInitialInterval(Duration.ofSeconds(1))
                    .setBackoffCoefficient(2.0)
                    .build())
            .build();

    // Other services, reached through Nexus.
    private final ImsNexusService ims = Workflow.newNexusServiceStub(ImsNexusService.class, NEXUS_OPTIONS);
    private final OmsNexusService oms = Workflow.newNexusServiceStub(OmsNexusService.class, NEXUS_OPTIONS);
    private final SmsNexusService sms = Workflow.newNexusServiceStub(SmsNexusService.class, NEXUS_OPTIONS);

    // WMS's own activities, on this workflow's queue.
    private final WmsActivities wmsActivities = Workflow.newActivityStub(WmsActivities.class, WMS_ACTIVITY_OPTIONS);
    private final UpdateWaveStatusActivity updateWaveStatusActivity =
            Workflow.newActivityStub(UpdateWaveStatusActivity.class, WMS_ACTIVITY_OPTIONS);

    // Wave request
    private Long waveId;
    private String tenantId;
    private int totalOrders = 0;
    private String fulfillmentMode = "STANDARD";
    private String defaultCarrier;
    private String defaultServiceLevel;

    // Progress, exposed through queries
    private String status = "STARTED";
    private String currentStep = "INITIALIZING";
    private String blockingReason = null;
    private int ordersAllocated = 0;
    private int ordersPicked = 0;
    private int ordersPacked = 0;
    private int ordersShipped = 0;
    private int ordersFailed = 0;

    // Signals received
    private boolean allPicksCompleted = false;
    private boolean allPacksCompleted = false;
    private boolean cancelled = false;
    private String cancellationReason = null;

    // Per-order state
    private final Set<Long> ordersPickCompleted = new HashSet<>();
    private final Set<Long> ordersPackCompleted = new HashSet<>();
    private final Map<Long, String> orderStatuses = new HashMap<>();
    private final Map<Long, String> orderReservationIds = new HashMap<>();
    private final List<Long> failedOrderIds = new ArrayList<>();
    private final List<OrderShipmentResult> orderShipments = new ArrayList<>();

    // Per-shipment state, and the work people have asked for but the workflow hasn't done yet
    private final Map<Long, ShipmentStateDTO> shipmentStates = new HashMap<>();
    private final Map<Long, FetchedRatesDTO> fetchedRatesMap = new HashMap<>();
    private final Set<Long> shipmentsToFetchRates = new HashSet<>();
    private final Set<Long> shipmentsToGenerateLabel = new HashSet<>();
    private final Set<Long> shipmentsToConfirm = new HashSet<>();

    @Override
    public WaveExecutionResult execute(WaveExecutionRequest request) {
        initialize(request);

        try {
            allocateInventory(request);

            if (cancelled) {
                return handleCancellation(request);
            }

            markOrdersReserved(request);

            createPickTasks(request);

            waitForPicks();

            if (cancelled) {
                return handleCancellation(request);
            }

            consumeInventory(request);

            waitForPacks();

            if (cancelled) {
                return handleCancellation(request);
            }

            createShipments(request);

            shipOrders();

            if (cancelled) {
                return handleCancellation(request);
            }

            return completeWave();
        } catch (Exception e) {
            markWaveFailed(e);

            throw e;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------------
    // Steps
    // ---------------------------------------------------------------------------------------------------------------------

    private void initialize(WaveExecutionRequest request) {
        waveId = request.getWaveId();
        tenantId = request.getTenantId();
        totalOrders = request.getOrders().size();

        fulfillmentMode = request.getFulfillmentMode() != null ? request.getFulfillmentMode() : "STANDARD";
        defaultCarrier = request.getDefaultCarrier();
        defaultServiceLevel = request.getDefaultServiceLevel();

        for (WaveOrderDTO order : request.getOrders()) {
            orderStatuses.put(order.getOrderId(), "PENDING");
        }
    }

    /** Step 1. An order whose allocation fails is dropped from the rest of the wave; the other orders carry on. */
    private void allocateInventory(WaveExecutionRequest request) {
        currentStep = "ALLOCATING_INVENTORY";
        status = "ALLOCATING";

        for (WaveOrderDTO order : request.getOrders()) {
            if (cancelled) {
                break;
            }

            try {
                allocateInventoryForOrder(order);

                orderStatuses.put(order.getOrderId(), "ALLOCATED");
                ordersAllocated++;
            } catch (Exception e) {
                markOrderFailed(order.getOrderId(), "ALLOCATION_FAILED");
            }
        }
    }

    /** Step 2. */
    private void markOrdersReserved(WaveExecutionRequest request) {
        currentStep = "MARKING_RESERVED";
        status = "RESERVED";

        for (WaveOrderDTO order : activeOrders(request)) {
            MarkOrderReservedRequest reservedRequest = MarkOrderReservedRequest.builder()
                    .orderId(order.getOrderId())
                    .reservationId(orderReservationIds.get(order.getOrderId()))
                    .build();

            oms.markOrderReserved(reservedRequest);

            orderStatuses.put(order.getOrderId(), "RESERVED");
        }
    }

    /** Step 3. One activity call creates the pick tasks for every line in the wave. */
    private void createPickTasks(WaveExecutionRequest request) {
        currentStep = "CREATING_PICK_TASKS";
        status = "PICKING";

        List<PickItemDTO> pickItems = new ArrayList<>();

        for (WaveOrderDTO order : activeOrders(request)) {
            for (OrderLineDTO line : order.getOrderLines()) {
                pickItems.add(PickItemDTO.builder().orderId(order.getOrderId()).sku(line.getSku()).quantity(line.getQuantity()).build());
            }

            orderStatuses.put(order.getOrderId(), "PICKING");
        }

        CreatePickWaveRequest pickRequest = CreatePickWaveRequest.builder()
                .waveId(waveId)
                .facilityId(request.getFacilityId())
                .strategy("WAVE")
                .items(pickItems)
                .build();

        wmsActivities.createPickWave(pickRequest);
    }

    /** Step 4. */
    private void waitForPicks() {
        currentStep = "WAITING_FOR_PICKS";
        blockingReason = "Waiting for all picks to complete";

        Workflow.await(() -> allPicksCompleted || cancelled);

        blockingReason = null;
    }

    /** Step 5. */
    private void consumeInventory(WaveExecutionRequest request) {
        currentStep = "CONSUMING_INVENTORY";

        for (WaveOrderDTO order : activeOrders(request)) {
            consumeInventoryForOrder(order);

            orderStatuses.put(order.getOrderId(), "PICKED");
            ordersPicked++;
        }
    }

    /** Step 6. */
    private void waitForPacks() {
        currentStep = "WAITING_FOR_PACKS";
        status = "PACKING";
        blockingReason = "Waiting for all packs to complete";

        Workflow.await(() -> allPacksCompleted || cancelled);

        blockingReason = null;
    }

    /** Step 7. An order whose shipment can't be created is dropped; the other orders carry on. */
    private void createShipments(WaveExecutionRequest request) {
        currentStep = "CREATING_SHIPMENTS";
        status = "SHIPPING";

        for (WaveOrderDTO order : activeOrders(request)) {
            try {
                ShipmentStateDTO shipmentState = createShipmentForOrder(order, request.getFacilityId());

                shipmentStates.put(shipmentState.getShipmentId(), shipmentState);
                orderStatuses.put(order.getOrderId(), "SHIPMENT_CREATED");
                ordersPacked++;
            } catch (Exception e) {
                markOrderFailed(order.getOrderId(), "SHIPMENT_FAILED");
            }
        }
    }

    /**
     * Step 8. AUTO_SHIP labels and confirms every shipment straight away. STANDARD and EXPRESS wait for people: the loop sleeps
     * until a signal queues work (fetch rates, print a label, confirm shipped), does that work, and repeats until every shipment
     * is confirmed. Rate shopping is STANDARD only.
     */
    private void shipOrders() {
        if ("AUTO_SHIP".equals(fulfillmentMode)) {
            currentStep = "AUTO_SHIPPING";

            autoShipAllOrders();

            return;
        }

        currentStep = "WAITING_FOR_SHIPMENTS";
        blockingReason = "Waiting for shipments: print labels and confirm shipped";

        while (!allShipmentsConfirmed() && !cancelled) {
            Workflow.await(() -> hasQueuedShipmentWork() || allShipmentsConfirmed() || cancelled);

            processQueuedRateFetches();

            for (Long shipmentId : drain(shipmentsToGenerateLabel)) {
                generateLabelForShipment(shipmentId);
            }

            for (Long shipmentId : drain(shipmentsToConfirm)) {
                confirmShipment(shipmentId);
            }
        }

        blockingReason = null;
    }

    /** Step 9. */
    private WaveExecutionResult completeWave() {
        currentStep = "UPDATING_WAVE_STATUS";

        updateWaveStatus("COMPLETED");

        currentStep = "COMPLETED";
        status = "COMPLETED";

        return WaveExecutionResult.builder()
                .waveId(waveId)
                .finalStatus("COMPLETED")
                .totalOrders(totalOrders)
                .successfulOrders(ordersShipped)
                .failedOrders(ordersFailed)
                .orderShipments(orderShipments)
                .build();
    }

    /** Compensation for a cancelled wave: give back every reservation that was made. */
    private WaveExecutionResult handleCancellation(WaveExecutionRequest request) {
        status = "CANCELLED";
        currentStep = "RELEASING_INVENTORY";

        for (WaveOrderDTO order : request.getOrders()) {
            String reservationId = orderReservationIds.get(order.getOrderId());

            if (reservationId != null) {
                ReleaseInventoryRequest releaseRequest = ReleaseInventoryRequest.builder()
                        .orderId(String.valueOf(order.getOrderId()))
                        .reservationId(reservationId)
                        .reason(cancellationReason)
                        .build();

                ims.releaseInventory(releaseRequest);
            }

            orderStatuses.put(order.getOrderId(), "CANCELLED");
        }

        updateWaveStatus("CANCELLED");

        currentStep = "CANCELLED";

        return WaveExecutionResult.builder()
                .waveId(waveId)
                .finalStatus("CANCELLED")
                .totalOrders(totalOrders)
                .successfulOrders(0)
                .failedOrders(totalOrders)
                .orderShipments(List.of())
                .build();
    }

    /** Best effort: record the failure in the database without hiding the original error. */
    private void markWaveFailed(Exception error) {
        status = "FAILED";
        currentStep = "FAILED";
        blockingReason = error.getMessage();

        try {
            updateWaveStatus("FAILED");
        } catch (Exception ignored) {
            // The original error is rethrown by the caller; a failed status update must not replace it.
        }
    }

    // ---------------------------------------------------------------------------------------------------------------------
    // Per-order and per-shipment work
    // ---------------------------------------------------------------------------------------------------------------------

    private void allocateInventoryForOrder(WaveOrderDTO order) {
        String reservationId = null;

        for (OrderLineDTO line : order.getOrderLines()) {
            AllocateInventoryRequest allocateRequest = AllocateInventoryRequest.builder()
                    .orderId(order.getOrderId())
                    .sku(line.getSku())
                    .quantity(line.getQuantity())
                    .build();

            AllocateInventoryResult result = ims.allocate(allocateRequest);

            reservationId = result.getReservationId();
        }

        orderReservationIds.put(order.getOrderId(), reservationId);
    }

    private void consumeInventoryForOrder(WaveOrderDTO order) {
        String reservationId = orderReservationIds.get(order.getOrderId());

        for (OrderLineDTO line : order.getOrderLines()) {
            ConsumeInventoryRequest consumeRequest = ConsumeInventoryRequest.builder()
                    .orderId(String.valueOf(order.getOrderId()))
                    .reservationId(reservationId)
                    .sku(line.getSku())
                    .quantity(line.getQuantity())
                    .build();

            ims.consumeInventory(consumeRequest);
        }
    }

    /** STANDARD waits for a person to pick a rate, so the carrier starts as PENDING; EXPRESS uses the wave's default carrier. */
    private ShipmentStateDTO createShipmentForOrder(WaveOrderDTO order, Long facilityId) {
        boolean ratePickedLater = "STANDARD".equals(fulfillmentMode);

        String carrier = ratePickedLater ? "PENDING" : defaultCarrierOrUsps();
        String serviceLevel = ratePickedLater ? "STANDARD" : defaultServiceLevelOrGround();

        CreateShipmentRequest shipmentRequest = CreateShipmentRequest.builder()
                .tenantId(tenantId)
                .orderId(order.getOrderId())
                .facilityId(facilityId)
                .carrier(carrier)
                .serviceLevel(serviceLevel)
                .shipTo(order.getShipTo())
                .build();

        CreateShipmentResult shipmentResult = sms.createShipment(shipmentRequest);

        return ShipmentStateDTO.builder()
                .shipmentId(shipmentResult.getShipmentId())
                .orderId(order.getOrderId())
                .status("CREATED")
                .carrier(carrier)
                .serviceLevel(serviceLevel)
                .build();
    }

    private void processQueuedRateFetches() {
        if (!"STANDARD".equals(fulfillmentMode)) {
            // Only STANDARD offers rate shopping; drop any stray requests.
            shipmentsToFetchRates.clear();

            return;
        }

        for (Long shipmentId : drain(shipmentsToFetchRates)) {
            fetchRatesForShipment(shipmentId);
        }
    }

    /** Asks all three carriers at once. USPS and UPS answer straight away; the FedEx simulation fails 4 times first. */
    private void fetchRatesForShipment(Long shipmentId) {
        ShipmentStateDTO shipment = shipmentStates.get(shipmentId);

        if (shipment == null) {
            return;
        }

        FetchedRatesDTO ratesState = FetchedRatesDTO.builder()
                .shipmentId(shipmentId)
                .status("FETCHING")
                .uspsStatus("FETCHING")
                .upsStatus("FETCHING")
                .fedexStatus("FETCHING")
                .rates(new ArrayList<>())
                .build();

        fetchedRatesMap.put(shipmentId, ratesState);

        FetchRatesRequest request = FetchRatesRequest.builder()
                .tenantId(tenantId)
                .shipmentId(shipmentId)
                .orderId(shipment.getOrderId())
                .build();

        NexusOperationHandle<FetchRatesResult> usps = Workflow.startNexusOperation(sms::fetchUSPSRates, request);
        NexusOperationHandle<FetchRatesResult> ups = Workflow.startNexusOperation(sms::fetchUPSRates, request);
        NexusOperationHandle<FetchRatesResult> fedex = Workflow.startNexusOperation(sms::fetchFedExRates, request);

        List<CarrierRateDTO> allRates = new ArrayList<>();

        allRates.addAll(usps.getResult().get().getRates());
        ratesState.setUspsStatus("COMPLETED");

        allRates.addAll(ups.getResult().get().getRates());
        ratesState.setUpsStatus("COMPLETED");

        allRates.addAll(fedex.getResult().get().getRates());
        ratesState.setFedexStatus("COMPLETED");

        ratesState.setRates(allRates);
        ratesState.setStatus("COMPLETED");
    }

    private void generateLabelForShipment(Long shipmentId) {
        ShipmentStateDTO shipment = shipmentStates.get(shipmentId);

        if (shipment == null) {
            return;
        }

        GenerateShippingLabelRequest labelRequest = GenerateShippingLabelRequest.builder()
                .tenantId(tenantId)
                .shipmentId(shipmentId)
                .orderId(shipment.getOrderId())
                .carrier(shipment.getCarrier())
                .serviceLevel(shipment.getServiceLevel())
                .build();

        GenerateShippingLabelResult labelResult = sms.generateLabel(labelRequest);

        shipment.setTrackingNumber(labelResult.getTrackingNumber());
        shipment.setLabelUrl(labelResult.getLabelUrl());
        shipment.setStatus("LABEL_GENERATED");
    }

    /** Confirms the shipment in SMS, then marks its order SHIPPED in OMS straight away rather than waiting for the whole wave. */
    private void confirmShipment(Long shipmentId) {
        ShipmentStateDTO shipment = shipmentStates.get(shipmentId);

        if (shipment == null) {
            return;
        }

        // Workflow time, not Instant.now(), so the timestamp is the same when the workflow replays.
        Instant shippedAt = Instant.ofEpochMilli(Workflow.currentTimeMillis());

        ConfirmShipmentRequest confirmRequest = ConfirmShipmentRequest.builder()
                .tenantId(tenantId)
                .shipmentId(shipmentId)
                .orderId(shipment.getOrderId())
                .shippedAt(shippedAt)
                .build();

        sms.confirmShipment(confirmRequest);

        shipment.setStatus("SHIPPED");

        MarkOrderShippedRequest shippedRequest = MarkOrderShippedRequest.builder()
                .orderId(shipment.getOrderId())
                .shipmentId(shipment.getShipmentId())
                .trackingNumber(shipment.getTrackingNumber())
                .carrier(shipment.getCarrier())
                .build();

        oms.markOrderShipped(shippedRequest);

        OrderShipmentResult orderShipment = OrderShipmentResult.builder()
                .orderId(shipment.getOrderId())
                .shipmentId(shipment.getShipmentId())
                .trackingNumber(shipment.getTrackingNumber())
                .status("SHIPPED")
                .build();

        orderShipments.add(orderShipment);
        orderStatuses.put(shipment.getOrderId(), "SHIPPED");
        ordersShipped++;
    }

    private void autoShipAllOrders() {
        for (ShipmentStateDTO shipment : shipmentStates.values()) {
            if ("SHIPPED".equals(shipment.getStatus())) {
                continue;
            }

            shipment.setCarrier(defaultCarrierOrUsps());
            shipment.setServiceLevel(defaultServiceLevelOrGround());

            generateLabelForShipment(shipment.getShipmentId());

            confirmShipment(shipment.getShipmentId());
        }
    }

    // ---------------------------------------------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------------------------------------------

    private void updateWaveStatus(String waveStatus) {
        UpdateWaveStatusRequest updateRequest = UpdateWaveStatusRequest.builder()
                .tenantId(tenantId)
                .waveId(waveId)
                .status(waveStatus)
                .build();

        updateWaveStatusActivity.updateStatus(updateRequest);
    }

    private void markOrderFailed(Long orderId, String failedStatus) {
        orderStatuses.put(orderId, failedStatus);
        failedOrderIds.add(orderId);
        ordersFailed++;
    }

    /** The orders still in the wave: everything except those that already failed. */
    private List<WaveOrderDTO> activeOrders(WaveExecutionRequest request) {
        return request.getOrders().stream().filter(order -> !failedOrderIds.contains(order.getOrderId())).toList();
    }

    private boolean allShipmentsConfirmed() {
        if (shipmentStates.isEmpty()) {
            return false;
        }

        return shipmentStates.values().stream().allMatch(shipment -> "SHIPPED".equals(shipment.getStatus()));
    }

    private boolean hasQueuedShipmentWork() {
        return !shipmentsToFetchRates.isEmpty() || !shipmentsToGenerateLabel.isEmpty() || !shipmentsToConfirm.isEmpty();
    }

    /** Takes every queued shipment id off the queue, so a signal that arrives during processing is handled on the next pass. */
    private static List<Long> drain(Set<Long> queue) {
        List<Long> shipmentIds = new ArrayList<>(queue);

        queue.clear();

        return shipmentIds;
    }

    private String defaultCarrierOrUsps() {
        return defaultCarrier != null ? defaultCarrier : "USPS";
    }

    private String defaultServiceLevelOrGround() {
        return defaultServiceLevel != null ? defaultServiceLevel : "GROUND";
    }

    // ---------------------------------------------------------------------------------------------------------------------
    // Signals
    // ---------------------------------------------------------------------------------------------------------------------

    @Override
    public void allPicksCompleted() {
        allPicksCompleted = true;
    }

    @Override
    public void allPacksCompleted() {
        allPacksCompleted = true;
    }

    @Override
    public void cancelWave(String reason) {
        cancelled = true;
        cancellationReason = reason;
    }

    @Override
    public void orderPickCompleted(Long orderId) {
        ordersPickCompleted.add(orderId);
    }

    @Override
    public void orderPackCompleted(Long orderId) {
        ordersPackCompleted.add(orderId);
    }

    @Override
    public void printLabel(Long shipmentId) {
        ShipmentStateDTO shipment = shipmentStates.get(shipmentId);

        if (shipment != null && ("CREATED".equals(shipment.getStatus()) || "RATE_SELECTED".equals(shipment.getStatus()))) {
            shipmentsToGenerateLabel.add(shipmentId);
        }
    }

    @Override
    public void shipmentConfirmed(Long shipmentId) {
        ShipmentStateDTO shipment = shipmentStates.get(shipmentId);

        if (shipment != null && "LABEL_GENERATED".equals(shipment.getStatus())) {
            shipmentsToConfirm.add(shipmentId);
        }
    }

    @Override
    public void fetchRates(Long shipmentId) {
        ShipmentStateDTO shipment = shipmentStates.get(shipmentId);

        if (shipment != null && "CREATED".equals(shipment.getStatus())) {
            shipmentsToFetchRates.add(shipmentId);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------------
    // Update: rateSelected
    // ---------------------------------------------------------------------------------------------------------------------

    /** Rejects a bad rate selection before it is written to history. Must not change state or block. */
    @Override
    public void validateRateSelected(Long shipmentId, String carrier, String serviceLevel) {
        if (carrier == null || carrier.isBlank() || serviceLevel == null || serviceLevel.isBlank()) {
            throw new IllegalArgumentException("carrier and serviceLevel are required");
        }

        ShipmentStateDTO shipment = shipmentStates.get(shipmentId);

        if (shipment == null) {
            throw new IllegalArgumentException("Unknown shipmentId: " + shipmentId);
        }

        if (!"CREATED".equals(shipment.getStatus())) {
            throw new IllegalStateException("Rate can only be selected while shipment is CREATED (was " + shipment.getStatus() + ")");
        }
    }

    /** Saves the chosen rate in SMS, then returns the updated shipment to the caller. */
    @Override
    public ShipmentStateDTO rateSelected(Long shipmentId, String carrier, String serviceLevel) {
        ShipmentStateDTO shipment = shipmentStates.get(shipmentId);

        SelectRateRequest selectRequest = SelectRateRequest.builder()
                .tenantId(tenantId)
                .shipmentId(shipmentId)
                .carrier(carrier)
                .serviceLevel(serviceLevel)
                .build();

        sms.selectRate(selectRequest);

        shipment.setCarrier(carrier);
        shipment.setServiceLevel(serviceLevel);
        shipment.setStatus("RATE_SELECTED");

        return shipment;
    }

    // ---------------------------------------------------------------------------------------------------------------------
    // Queries
    // ---------------------------------------------------------------------------------------------------------------------

    @Override
    public WaveStatusDTO getWaveStatus() {
        return WaveStatusDTO.builder()
                .waveId(waveId)
                .status(status)
                .currentStep(currentStep)
                .blockingReason(blockingReason)
                .totalOrders(totalOrders)
                .ordersAllocated(ordersAllocated)
                .ordersPicked(ordersPicked)
                .ordersPacked(ordersPacked)
                .ordersShipped(ordersShipped)
                .ordersFailed(ordersFailed)
                .orderStatuses(new HashMap<>(orderStatuses))
                .failedOrderIds(new ArrayList<>(failedOrderIds))
                .build();
    }

    @Override
    public String getCurrentStep() {
        return currentStep;
    }

    @Override
    public String getBlockingReason() {
        return blockingReason;
    }

    @Override
    public Map<Long, ShipmentStateDTO> getShipmentStates() {
        return new HashMap<>(shipmentStates);
    }

    @Override
    public FetchedRatesDTO getFetchedRates(Long shipmentId) {
        FetchedRatesDTO rates = fetchedRatesMap.get(shipmentId);

        if (rates == null) {
            return FetchedRatesDTO.builder().shipmentId(shipmentId).status("PENDING").rates(List.of()).build();
        }

        return rates;
    }
}
