# WaveExecutionWorkflow deep dive

`WaveExecutionWorkflow` runs one pick wave from inventory allocation to shipment. It is the only workflow in Tempest. Everything
else is either plain CRUD in `tempest-api` or a single durable step behind a Nexus operation.

Code: `wms-worker/.../temporal/workflow/WaveExecutionWorkflow.java` (interface) and
`wms-worker/.../temporal/workflow/impl/WaveExecutionWorkflowImpl.java`.

How it reaches the other services is covered in [nexus-routing.md](nexus-routing.md). The work still to do (many steps below
are simulated today) is in [ROADMAP.md](ROADMAP.md).

---

## Who does what

| Piece | Namespace / queue | Role |
|---|---|---|
| Next.js UI | (client) | Starts the workflow, sends signals, runs queries and updates. It is the only Temporal client. |
| `WaveExecutionWorkflow` | `tempest-wms` / `wms-tasks` | Decides what happens next and waits on people. Holds the wave's state. |
| WMS activities | `tempest-wms` / `wms-tasks` | `createPickWave`, `updateStatus`. WMS's own database work. |
| IMS, OMS, SMS | their own namespaces, behind Nexus | Inventory, order status and shipping, each a Nexus operation backed by a Standalone Activity. |
| `tempest-api` | (no Temporal) | Wave and order CRUD. Releasing a wave sets it `RELEASED` there before the UI starts the workflow. |

Ground rules the code follows:

- **The workflow owns intent, the services own data.** The workflow never touches a database; activities do.
- **Every activity is idempotent.** A retried activity may run again after a partial success.
- **Any service can disappear.** Cross-service calls are Nexus operations with a 1-hour timeout; activities retry on their own
  policy.
- **Workflow code is deterministic.** Time comes from `Workflow.currentTimeMillis()`; there's no I/O and no randomness.

---

## The flow

```mermaid
sequenceDiagram
    participant UI as Next.js UI
    participant WF as WaveExecutionWorkflow (WMS)
    participant IMS as IMS (Nexus)
    participant OMS as OMS (Nexus)
    participant SMS as SMS (Nexus)

    UI->>WF: start (wave-execution-{waveId})
    WF->>IMS: allocate (per order line)
    WF->>OMS: markOrderReserved (per order)
    WF->>WF: createPickWave (local activity)
    Note over WF: wait for allPicksCompleted
    UI->>WF: signal allPicksCompleted
    WF->>IMS: consumeInventory (per order line)
    Note over WF: wait for allPacksCompleted
    UI->>WF: signal allPacksCompleted
    WF->>SMS: createShipment (per order)
    loop until every shipment is confirmed
        UI->>WF: signal fetchRates / update rateSelected / signal printLabel / signal shipmentConfirmed
        WF->>SMS: fetch*Rates, selectRate, generateLabel, confirmShipment
        WF->>OMS: markOrderShipped (on each confirm)
    end
    WF->>WF: updateStatus COMPLETED (local activity)
```

`execute()` reads as one call per step:

| # | Method | What happens | Calls |
|---|---|---|---|
| 1 | `allocateInventory` | Reserve stock for every line of every order. An order whose allocation fails is dropped from the rest of the wave. | `ims.allocate` |
| 2 | `markOrdersReserved` | Move each remaining order to `RESERVED`. | `oms.markOrderReserved` |
| 3 | `createPickTasks` | One call creates pick tasks for every line in the wave. | WMS `createPickWave` |
| 4 | `waitForPicks` | Wait for the `allPicksCompleted` signal (or a cancel). | none |
| 5 | `consumeInventory` | Take the picked stock off the books. | `ims.consumeInventory` |
| 6 | `waitForPacks` | Wait for the `allPacksCompleted` signal (or a cancel). | none |
| 7 | `createShipments` | Create a shipment per order. An order whose shipment fails is dropped. | `sms.createShipment` |
| 8 | `shipOrders` | Ship, according to the fulfillment mode (below). | SMS and OMS |
| 9 | `completeWave` | Mark the wave `COMPLETED`. | WMS `updateStatus` |

After each wait, a `cancelWave` signal sends the workflow to `handleCancellation` instead of the next step.

### Fulfillment modes (step 8)

| Mode | Carrier | What people do |
|---|---|---|
| `AUTO_SHIP` | Wave default (USPS / GROUND if unset) | Nothing. The workflow generates every label and confirms every shipment itself. |
| `EXPRESS` | Wave default | Print each label and confirm each shipment. No rate shopping. |
| `STANDARD` | Starts as `PENDING`; chosen per shipment | Optionally fetch rates and pick one, then print the label and confirm. |

In `EXPRESS` and `STANDARD`, the workflow loops:

1. Sleep until a signal queues work, every shipment is confirmed, or the wave is cancelled.
2. Do the queued work: rate fetches (STANDARD only), then labels, then confirmations.
3. Repeat.

Each queue is drained before it's processed, so a signal that arrives mid-processing is handled on the next pass.

**Rate shopping** asks USPS, UPS and FedEx at once: three Nexus operations started with `Workflow.startNexusOperation`, then
awaited. The FedEx simulation fails its first four attempts on purpose, to show retries: its operation uses the carrier retry
policy (10 attempts) and succeeds on the fifth.

**Confirming a shipment** calls `sms.confirmShipment` and then, right away, `oms.markOrderShipped` for that order, without
waiting for the rest of the wave.

---

## Talking to the workflow

The UI does all of this through `ui/src/services/wave-workflow.ts` (`signalWave`, `queryWave`, `updateWave`), called from the
server actions in `ui/src/app/actions/waves.ts`. Names and positional arguments must match the Java interface exactly, because
the call crosses languages by name.

### Signals

| Signal | Effect | Sent from |
|---|---|---|
| `allPicksCompleted()` | Ends step 4 | Wave detail page |
| `allPacksCompleted()` | Ends step 6 | Wave detail page |
| `cancelWave(reason)` | Cancels at the next wait; runs compensation | Wave cancel action |
| `fetchRates(shipmentId)` | Queues a rate fetch (STANDARD, shipment `CREATED`) | Rate shopping modal |
| `printLabel(shipmentId)` | Queues label generation (shipment `CREATED` or `RATE_SELECTED`) | Shipments card |
| `shipmentConfirmed(shipmentId)` | Queues confirmation (shipment `LABEL_GENERATED`) | Shipments card |
| `orderPickCompleted(orderId)`, `orderPackCompleted(orderId)` | Recorded, but nothing reads them yet | Not sent by the UI |

Signals that arrive in the wrong shipment state are ignored.

### Update

`rateSelected(shipmentId, carrier, serviceLevel)` is an **update**, because the UI needs the result.

- **Validation:** `validateRateSelected` rejects a blank carrier or service level, an unknown shipment, or a shipment that isn't
  `CREATED`. A rejected update is never written to history.
- **Handler:** it saves the choice in SMS (`sms.selectRate`), moves the shipment to `RATE_SELECTED`, and returns the updated
  shipment.

### Queries

| Query | Returns | Used by |
|---|---|---|
| `getCurrentStep()` | Step name, e.g. `WAITING_FOR_PICKS` | Wave status polling |
| `getBlockingReason()` | What the workflow is waiting for, or `null` | Wave status polling |
| `getShipmentStates()` | Shipment id → carrier, status, tracking number | Shipments card |
| `getFetchedRates(shipmentId)` | Per-carrier fetch status and the rates | Rate shopping modal |
| `getWaveStatus()` | Everything above, plus per-order statuses and counters | Not used by the UI yet |

---

## Failure handling

| Situation | What happens |
|---|---|
| An activity fails | It retries on its own policy: 30s per attempt, up to 5 attempts, starting at 1s and doubling. Carrier rates allow 10 attempts, backoff 1.5. |
| A service's worker is down | The Nexus operation stays pending, and shows Blocked once the circuit breaker opens. It resumes when the worker returns. The wave fails only after the 1-hour operation timeout. |
| One order's allocation or shipment creation fails | That order is marked `ALLOCATION_FAILED` / `SHIPMENT_FAILED`, counted in `ordersFailed`, and dropped. The rest of the wave continues. |
| Anything else throws | The workflow records `FAILED`, tries (best effort) to set the wave `FAILED` in the database, and rethrows. |
| The WMS worker itself restarts | The workflow replays its history and continues where it was. |
| The wave is cancelled | `handleCancellation` releases each order's reservation through `ims.releaseInventory`, marks the orders `CANCELLED` in the workflow's state, and sets the wave `CANCELLED`. |

Known gaps, all listed in Phase 0 of the [roadmap](ROADMAP.md):

- The database has no `FAILED` wave status, so the failure update throws.
- Cancelling releases inventory even after it has been consumed.
- Cancelling never cancels shipments or OMS orders.
- Only the last reservation id per order is kept.

---

## Configuration in one place

| Setting | Where | Value |
|---|---|---|
| Nexus operation timeout | `WaveExecutionWorkflowImpl.NEXUS_OPERATION_TIMEOUT` | 1 hour |
| WMS activity options | `WaveExecutionWorkflowImpl.WMS_ACTIVITY_OPTIONS` | 30s, 5 attempts |
| IMS/OMS/SMS activity options | `tempest-temporal/.../nexus/ActivityStartOptions.java` | 30s, 5 attempts; carrier rates 10 attempts |
| Endpoint for each service | `wms-worker/.../config/TemporalWorkerConfig.java` | `tempest-ims`, `tempest-oms`, `tempest-sms` |
| Workflow id | `ui/src/services/temporal-client.ts` | `wave-execution-{waveId}` (started with `USE_EXISTING`, so releasing twice is safe) |
