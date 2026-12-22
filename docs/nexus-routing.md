# How the services call each other: Nexus

The wave workflow runs in WMS but needs IMS (inventory), OMS (orders) and SMS (shipping) along the way. Each of those services
lives in its own Temporal namespace and exposes a **Nexus service**: a typed contract the wave workflow calls without knowing
anything about the other service's namespace, task queue or code.

Every Nexus operation is backed by a **Standalone Activity**. Each cross-service call is one durable step, so the handler starts
one activity and the operation completes when that activity returns. No wrapper workflow is needed.

## The pieces

```mermaid
flowchart LR
    subgraph wms [namespace tempest-wms]
        UI[Next.js UI<br/>Temporal client] -->|start / signal / query / update| WF[WaveExecutionWorkflow<br/>wms-tasks]
        WF -->|activities| WMSA[WmsActivities<br/>UpdateWaveStatusActivity]
    end

    WF -->|ImsNexusService| EI((endpoint<br/>tempest-ims))
    WF -->|OmsNexusService| EO((endpoint<br/>tempest-oms))
    WF -->|SmsNexusService| ES((endpoint<br/>tempest-sms))

    subgraph ims [namespace tempest-ims]
        EI --> HI[ImsNexusServiceImpl<br/>ims-tasks] -->|Standalone Activity| AI[ImsActivities]
    end

    subgraph oms [namespace tempest-oms]
        EO --> HO[OmsNexusServiceImpl<br/>oms-tasks] -->|Standalone Activity| AO[OmsActivities]
    end

    subgraph sms [namespace tempest-sms]
        ES --> HS[SmsNexusServiceImpl<br/>sms-tasks] -->|Standalone Activity| AS[SmsActivities<br/>Fetch*RatesActivity]
    end
```

| Piece | Where | What it does |
|---|---|---|
| Service contract | `contracts/{ims,oms,sms}.nexusrpc.yaml` | The only thing callers share with a service: operation names plus request and result types. |
| Generated code | Handler: `{ims,oms,sms}-worker/.../temporal/nexus/contract/`. Caller: `wms-worker/.../temporal/nexus/{ims,oms,sms}/` | Java generated from the contract by `scripts/generate-contracts.sh`. Committed, never edited by hand. |
| Endpoint name | `wms-worker/.../config/NexusEndpoints.java` | `tempest-ims`, `tempest-oms`, `tempest-sms`. |
| Endpoint | Temporal server, created by `scripts/temporal-setup.sh` | Routes an endpoint name to a namespace and task queue. |
| Endpoint mapping | `wms-worker/.../config/TemporalWorkerConfig.java` | The one place that says which endpoint serves each contract. The workflow code never names an endpoint. |
| Handler | `{ims,oms,sms}-worker/.../temporal/nexus/*NexusServiceImpl.java` | One `@TemporalOperation` method per operation. Each starts the matching activity with `client.startActivity(...)`. |
| Activity options | `tempest-temporal/.../temporal/nexus/ActivityStartOptions.java` | Activity id from the Nexus request id, 30s per attempt, and retries (5 attempts; 10 for carrier rates). |
| Activities | `{ims,oms,sms}-worker/.../temporal/activities/` | Internal to their service. Nothing outside the service imports them. |

## Endpoints

| Endpoint | Target namespace | Target task queue | Contract |
|---|---|---|---|
| `tempest-ims` | `tempest-ims` | `ims-tasks` | `ImsNexusService`: `allocate`, `releaseInventory`, `consumeInventory` |
| `tempest-oms` | `tempest-oms` | `oms-tasks` | `OmsNexusService`: `markOrderReserved`, `markOrderShipped` |
| `tempest-sms` | `tempest-sms` | `sms-tasks` | `SmsNexusService`: `createShipment`, `generateLabel`, `confirmShipment`, `selectRate`, `fetchUspsRates`, `fetchUpsRates`, `fetchFedExRates` |

Each service keeps its own task queue. A queue's workers must all register the same handlers and activities, so the services can
never share one. That separation is also what lets you kill one service without touching the others.

## One call, step by step

`ims.allocate(request)` in the wave workflow:

1. The WMS worker records a `NexusOperationScheduled` event in the wave's history (namespace `tempest-wms`).
2. Temporal routes the request through endpoint `tempest-ims` to the `ims-tasks` queue in `tempest-ims`.
3. The IMS worker's `ImsNexusServiceImpl.allocate` handler starts a Standalone Activity, `ImsActivities.allocate`, with activity
   id `ims-allocate-<nexus request id>`, and returns right away. The wave records `NexusOperationStarted`.
4. The activity runs on the IMS worker, with its own retries.
5. When it finishes, Temporal delivers the result back to the wave (`NexusOperationCompleted`), and `ims.allocate` returns it.

The activity id comes from the Nexus request id, and a retried Nexus start request carries the same id. So a retry attaches to
the activity that's already running instead of allocating twice.

To see both sides, open the wave in `tempest-wms`, then follow the operation's link to the activity, or run
`temporal activity list -n tempest-ims`.

## Contracts

Each contract in `contracts/` is a NexGen schema: JSON Schema 2020-12 types plus a `services` section listing the operations.
[NexGen](https://github.com/temporalio/nexgen) generates the Java for both sides from it, so WMS and the service it calls never
share code, only the schema file. NexGen is pre-release; the generated code was made with v0.2.13.

- **Validation runs on both sides.** The generated types check every payload when it is read and when it is written. A request
  that breaks the contract, such as a quantity below 1 or a missing order id, fails as a non-retryable `BAD_REQUEST` before any
  handler code runs.
- **Unknown fields are rejected.** The types are closed (`additionalProperties: false`), so after adding a field, regenerate and
  deploy both sides together. Here that happens anyway, because both sides are in this repo.
- **Wire names are part of history.** The service name (the schema's `fqn`, such as `tempest.ims.v1.ImsNexusService`) and the
  operation names (such as `Allocate`) are recorded in each wave's history. Renaming either breaks waves that are still running.

## Adding an operation

1. Add the operation and its input and output types to the service's schema in `contracts/`, then run
   `./scripts/generate-contracts.sh`. That regenerates the Java for the handler and for the wave workflow.
2. Add the activity method to the owning service's activity interface and implementation. Make it idempotent.
3. Add a `@TemporalOperation` method to that service's `*NexusServiceImpl` that calls `client.startActivity(...)` with
   `ActivityStartOptions.forRequest("<service>-<operation>", context)`.
4. Call it from the workflow through the existing stub.

No endpoint or worker registration changes are needed for a new operation on an existing service.

Back an operation with a workflow (`client.startWorkflow(...)`) instead when it has several steps, waits on people, or needs
durable state.

## What the kill-a-service demo looks like now

Run `docker compose stop ims-worker` while a wave is allocating:

- **While it's down:** the wave shows a **pending Nexus operation** (`temporal workflow describe -n tempest-wms -w
  wave-execution-<id>`). Requests time out because no worker is polling `ims-tasks`.
- **After 5 consecutive failures:** Nexus's circuit breaker opens and the operation shows **Blocked: circuit breaker open**. It
  probes again every 60 seconds.
- **On restart:** `docker compose start ims-worker` brings the worker back. The next probe succeeds and the wave carries on, typically
  within a minute.
- **How long you can wait:** a wave fails only if a service stays down longer than the operation timeout (1 hour,
  `NEXUS_OPERATION_TIMEOUT` in `WaveExecutionWorkflowImpl`).

Stopping `wms-worker` is different: the wave workflow itself pauses, because it's WMS's own worker. On restart the workflow replays its
history and continues exactly where it was.

## Server requirements

- **Temporal Server 1.32 or newer.** Nexus is on by default from 1.31, and Standalone Activities are GA from 1.32.
- **`activity.enableCallbacks=true`** (dynamic config). An activity-backed operation can't report its result without it.
- **The frontend HTTP API (port 7243).** It's on by default in Temporal's own configs and the dev server.
- **Namespaces and endpoints.** Run `./scripts/temporal-setup.sh` once to create them.

Nexus Standalone Activities and the `@TemporalOperation` handler API are **pre-release** in the Java SDK (1.40.0), so their APIs
may change in future SDK versions.
