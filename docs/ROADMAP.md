# Tempest roadmap: from demo to working WMS

Tempest runs a convincing wave end to end today, but much of it is simulated: inventory is never checked, pick tasks are never
written, labels and rates are fake, and auth is mocked. This roadmap turns each stub into real behavior, in an order where every
phase leaves the app working and builds on the last.

Each item names the code it replaces, the schema it needs, and the Temporal pattern to use. File references are as of the Nexus
refactor (November 2026).

## How the system is shaped

- **One namespace per domain.** WMS runs the wave workflow. IMS, OMS and SMS are reached through Nexus endpoints, and each
  operation is backed by a Standalone Activity. New cross-domain capabilities should follow the same pattern: add an operation to
  the service's schema in `contracts/`, regenerate with `scripts/generate-contracts.sh`, then back it with an activity in the owning
  worker.
- **Back an operation with a workflow** instead of a single activity when it has more than one step, waits on people, or needs
  durable intermediate state. Receiving and cycle counts below are examples.
- **CRUD stays in `tempest-api`.** Not everything is a workflow: single-service reads and writes are plain transactional
  endpoints.

---

## Phase 0: fix what's broken today

These are bugs in the current flow, and they come first because later phases build on this flow.

| Problem | Where | Fix |
|---|---|---|
| Waves start with no order lines or ship-to, so allocate, pick creation and consume do nothing. | `ui/src/app/waves/[id]/wave-detail-client.tsx` (`handleRelease`: "Would need to fetch from backend") | Build the workflow input on the server from the wave's orders in the database, not from client data. Make `WaveService.releaseWave` return the full `WaveExecutionRequest`. |
| `WaveStatus` has no `FAILED`, so the failure update throws and the wave stays `RELEASED`. | `tempest-domain/.../wms/entity/Wave.java`, `UpdateWaveStatusActivityImpl` | Add `FAILED` to the enum. Stop swallowing the update error silently; log it. |
| Only the last reservation id per order is kept, and consume uses it for every line. | `WaveExecutionWorkflowImpl.allocateInventoryForOrder` | Keep one reservation id per order line (`Map<Long, Map<String, String>>`, or one reservation per order returned by IMS). |
| The allocate result is never checked. | same | Treat `success=false` or a short `quantityAllocated` as an allocation failure for that order. |
| Cancel releases inventory even after it's been consumed, never cancels shipments, and never cancels orders in OMS. | `WaveExecutionWorkflowImpl.handleCancellation` | Compensate in reverse order of what happened: cancel shipments (SMS), release only unconsumed reservations (IMS), mark orders `CANCELLED` (OMS). Add `cancelShipment` and `markOrderCancelled` Nexus operations. |
| The UI calls endpoints that don't exist. | `ui/src/services/*-client.ts`: `/workflows/{id}/status`, `/facilities`, PUT/DELETE `/items/{id}`, `/shipments/{id}/parcels`, `/orders/{id}/shipments`, `/*/counts`, `/api/waves/{id}/pick-tasks` | Point `oms-client` at `/orders/{id}/workflow-status`. Add the missing endpoints as the phases below introduce them, or remove the dead calls. |
| One order can be put into several waves. | `WaveService.createWave` | Check each order exists, belongs to the tenant and is `AWAITING_WAVE`; move it to `IN_WAVE` in the same transaction. |
| `updateOrderStatus` isn't tenant-scoped. | `OrderService.updateOrderStatus` | Look up by id and tenant. |
| `@PreAuthorize` does nothing. | `tempest-api` controllers, `tempest-common/.../config/SecurityConfig.java` | Add `@EnableMethodSecurity` (pairs with real auth in Phase 6). |
| Rate fetching blocks label and confirm work for other shipments while FedEx retries. Each carrier's status already updates as its result arrives. | `WaveExecutionWorkflowImpl.fetchRatesForShipment` | Start the three operations, return to the loop, and record each result in a promise callback instead of waiting in line. |
| Order status counts include statuses nothing writes (`VALIDATED`, `IN_WAVE`, `PICKING`, `PACKING`). | `OrderService` counts, UI dashboard | Resolved by the state machines in Phase 3; until then, count only statuses that are written. |
| Every API error comes back as HTTP 500: wave not found, bad state transition, invalid `?status=`, duplicate SKU, missing tenant. | `tempest-api` (no `@RestControllerAdvice`) | Add an exception handler that maps not-found to 404, invalid input to 400, conflicts to 409 and a missing tenant to 403. |
| `WaveController.getWaves` ignores `facilityId` when `status` is also given. | `WaveController`, `WaveRepository.findByTenantIdAndFacilityIdAndStatus` (unused) | Use the combined query. |
| Two concurrent creates of the same external order id, or a duplicate SKU, hit the unique constraint and return 500. | `OrderService.createOrder`, `ItemController.createItem` | Check first, and translate a constraint violation into the idempotent result (order) or a 409 (item). |
| Several repository finders are unscoped despite their "must be tenant-scoped" docs. | `OrderRepository.findByOrderId`, `findByWorkflowId` | Add the tenant to each query. |
| `POST /api/waves/{id}/release` marks the wave released but never starts the workflow (only the `releaseWave` server action does). | `ui/src/app/api/waves/[id]/release/route.ts` | Have both paths go through one server-side release function. |
| The item page links to an edit page that doesn't exist; the shipments status filter does nothing. | `ui/src/app/items/[id]/page.tsx` (`/items/{id}/edit`), `ShipmentController.getShipments` | Add the edit page with the item update endpoint (Phase 1); honor `?status=`. |
| After a rate is selected, the rate dialog resets to its empty "Fetch Rates" state instead of closing (seen in end-to-end testing; the selection itself succeeds). | `ui/src/app/waves/[id]/rate-shopping-modal.tsx`, its parent in `shipments-card.tsx` | Check how the parent's open state and `router.refresh()` interact; likely related to the set-state-in-effect lint error below. |
| ESLint flags `setState` inside effects. | `ui/src/app/waves/[id]/rate-shopping-modal.tsx`, `ui/src/hooks/use-polling.ts` | Derive the state, or move the update into the event that causes it. |

---

## Phase 1: inventory foundation

Every later phase needs real inventory. This is the biggest gap: there is no inventory table at all today.

**Schema** (new Flyway migrations; never edit applied ones):
- `inventory_balances (tenant_id, facility_id, location_id, sku, on_hand, allocated)`, with `available = on_hand - allocated`
  computed. One row per SKU per location.
- `inventory_reservations (tenant_id, reservation_id, order_id, order_line_id, sku, location_id, quantity, status)`. Status is
  `ACTIVE`, `CONSUMED` or `RELEASED`.
- `inventory_movements`, an append-only ledger (`type: RECEIVE | ALLOCATE | RELEASE | CONSUME | ADJUST | MOVE`, quantity, from/to
  location, reference, actor). Balances are always explainable from movements.
- A foreign key from `order_lines.sku` to `items`.

**Code:**
- **Entities and APIs for facilities and locations.** The `facilities` and `locations` tables already exist but have no entity or
  endpoint. Add CRUD in `tempest-api` and a locations screen in the UI.
- **Real allocation** (replaces `ImsActivitiesImpl.allocate`, which always succeeds). In one transaction: pick locations by a
  rule (FIFO or fewest picks), lock the balance rows, check availability, insert reservations, write movements. Idempotent on
  `reservation_id`, which should come from the workflow, not be generated, so a retried activity finds its own reservation.
- **Real release and consume** (replaces the `ImsActivitiesImpl` stubs). Both are idempotent by reservation status.
- **Adjustments.** An API plus a ledger entry for manual on-hand corrections, with a reason code.
- **Item master.** Add the fields a warehouse needs: unit of measure, weight, dimensions, barcode/UPC, lot/serial tracking flags.
  Add the missing update and delete endpoints the UI already calls.

**Temporal:** allocation stays a single Standalone Activity behind `ImsNexusService.allocate`. It's one database transaction, so a
workflow would add nothing.

---

## Phase 2: inbound (receiving and putaway)

Today stock can only appear through seed data.

**Schema:** `purchase_orders` and `purchase_order_lines`; `asns` and `asn_lines` (advance shipping notices); `receipts` (what
actually arrived, per line, with lot and serial numbers).

**Flow:**
1. A PO or ASN is created through the API, or imported.
2. `ReceivingWorkflow` (new, in IMS's namespace, one per ASN) waits for dock check-in. That's a signal from the UI or scanner.
3. People report received lines with an **update** per line, so the receiver gets immediate validation: an over-receipt warning,
   an unknown SKU. Each accepted line writes a `RECEIVE` movement to a staging location.
4. The workflow generates **putaway tasks**, based on the item's preferred zone and capacity. Each one completes with an update
   that moves stock from staging to its bin (a `MOVE` movement).
5. Discrepancies (short, over, damaged) wait for a supervisor's decision, with a timer that escalates if nobody acts.

**Why a workflow:** receiving takes hours, waits on people several times, and must not lose a half-received truck when a worker
restarts.

---

## Phase 3: outbound execution (picking and packing for real)

**Wave planning** (replaces manual order selection). Rules for which `AWAITING_WAVE` orders go into a wave: carrier cutoff time,
priority, zone, capacity. Start with a "suggest a wave" API; later, a scheduled workflow that builds waves on a cadence.

**Pick tasks** (replaces `WmsActivitiesImpl.createPickWave`, which writes nothing):
- Write real `pick_tasks` rows (the table exists): one per reservation line, carrying the location from Phase 1.
- Make it idempotent on `(wave_id, order_line_id)`. The current ids from `System.currentTimeMillis()` aren't stable across
  retries.
- Order tasks by pick path (zone, then location code).

**Pick confirmation** (replaces the wave-level `allPicksCompleted` signal):
- **A `confirmPick(taskId, quantityPicked, locationScanned)` update per task.** The validator rejects a wrong location or
  over-picks before anything is written to history. The handler records the pick.
- **Short picks:** mark the task short, release the shortfall, and either re-allocate from another location or flag the order. The
  workflow decides, so the decision is durable.
- **Wave progress:** a wave is picked when all its tasks are done or resolved; no more separate signal.
- **Retire the unused signals.** The existing `orderPickCompleted` and `orderPackCompleted` signals were never sent by the UI;
  remove them, or make them the per-order milestone.

**Packing:**
- Pack stations record cartons in `parcels` (the table exists), with weight and dimensions, through an update per carton.
- Cartonization: suggest a box from item dimensions (first-fit-decreasing is enough to start).
- `ordersPacked` should count packed orders, not created shipments, as it does today.

**State machines** (replaces the free-form status strings):
- Java enums for order, wave, shipment and pick-task status, with explicit allowed transitions checked in the service layer.
- Use the same values in the UI models; today they drift (`OrderObject.ts` has statuses nothing writes).
- Add DB CHECK constraints in a new migration.

---

## Phase 4: shipping (real carriers)

**Carrier integration** (replaces the canned rates, the scripted FedEx failures, and the fake tracking numbers and label URLs):
- Put a `CarrierGateway` interface in sms-worker, with one implementation per provider. An aggregator (EasyPost, Shippo) is the
  fastest route; direct UPS/FedEx/USPS APIs come later if needed.
- Rating sends real parcel weights and dimensions (Phase 3) plus the destination. `FetchRatesRequest` and `CreateShipmentRequest`
  carry none of that today.
- `selectRate` must check that the chosen rate was one actually offered, and store its price.
- Label purchase is idempotent on the shipment id. It stores the label document (object storage) and its URL.
- Keep the FedEx failure simulation as a test or demo profile only.

**Manifesting and tracking:**
- End-of-day manifest per carrier: a scheduled workflow that closes the day's shipments.
- Tracking: a carrier webhook goes to `tempest-api`, which writes `tracking_events` (the table exists). The webhook also sends an
  update to a per-shipment `ShipmentTrackingWorkflow`, which advances the status to `IN_TRANSIT`, `DELIVERED` or `EXCEPTION`.
  The workflow has a timer that raises an exception if a shipment stops moving.
- Persist `ship_to` on shipments (the table has no address columns), so labels and the UI don't depend on the order record.

---

## Phase 5: inventory control

- **Cycle counts:**
  - A `CycleCountWorkflow` per count. It picks locations (ABC velocity, or never counted in N days), creates count tasks, and
    takes counts through updates.
  - If a count is off by more than a tolerance, the location gets a blind recount.
  - Variances post as `ADJUST` movements after approval.
- **Replenishment:** a scheduled workflow (Temporal Schedule) checks pick-face minimums and creates `MOVE` tasks from reserve
  storage. It's also triggered on demand by short picks from Phase 3.
- **Returns (RMA):** RMA creation, receipt against an RMA (reuse the receiving pattern), inspection and disposition (restock,
  refurbish, scrap), customer refund status.

---

## Phase 6: platform

- **Authentication:**
  - Replace `DemoAuthenticationFilter` (an unsigned JWT on every request) with an OIDC resource server, using the
    `issuer-uri` and `jwk-set-uri` already present in the dev and prod profiles.
  - Wire NextAuth to the same identity provider.
  - Send the access token from `ui/src/services/base-client.ts`.
- **Authorization:** define the roles (the unused `SecurityRoles` constants were removed) and enforce them with `@PreAuthorize`
  (enabled in Phase 0). In the UI, `route-protection.ts` must check roles instead of always allowing.
- **Tenancy:**
  - Tenants come from the token instead of a hard-coded `demo-tenant`.
  - Audit every repository call for tenant scoping.
  - Make the facility foreign keys tenant-aware.
- **Audit trail:** write `order_events` (the table exists but nothing writes it) on every status change, from the service layer.
- **Reporting:**
  - Count and summary endpoints, replacing the dashboard's habit of fetching full lists and counting in the browser.
  - Later, dashboards over `inventory_movements` and `tracking_events`.
- **Tests (there are none today):**
  - Service-layer unit tests.
  - Workflow tests with `TestWorkflowEnvironment` for each step and each compensation path.
  - Replay tests against recorded histories, run in CI before every workflow change.
  - Nexus integration tests against a real dev server. The in-process test server doesn't support activity-backed Nexus
    operations.
- **CI:** build, tests, `npm run format:check`, lint, and a docker-compose smoke test.
- **Operations:**
  - Two or more workers per task queue in production.
  - Alerting on `schedule_to_start_latency` and on Nexus circuit-breaker trips.
  - Worker Versioning, so workflow changes roll out without breaking running waves.

---

## Suggested order of delivery

1. **Phase 0, all of it.** It's small and makes today's demo honest.
2. **Phase 1, then the pick-task half of Phase 3.** These two together make allocation and picking real.
3. **Phase 6 auth and tests,** before anything faces real users.
4. **Phases 2, 4 and 5,** in whatever order the first real warehouse needs them.
