# Tempest — Warehouse Management System (MVP)

Tempest is a **Temporal-powered Warehouse Management System (WMS) MVP** designed to model a realistic order-to-ship supply chain using **modern distributed system patterns**.

The system is composed of multiple Spring Boot services, a Next.js frontend, PostgreSQL for persistence, and **Temporal** as the orchestration engine for long-running business workflows.

---

## 🏗️ High-Level Architecture

Tempest is built as a set of independently deployable services:

-    **Inventory Management Service (IMS)**
     Manages items, bills of materials (kits), inventory balances, and reservations.

-    **Order Management Service (OMS)**
     Manages orders, order lines, and order lifecycle state.

-    **Warehouse Management Service (WMS)**
     Handles warehouse execution such as pick waves, pick tasks, packing, and staging.

-    **Shipping Management Service (SMS)**
     Manages shipments, carrier integration, labels, and tracking.

-    **Temporal**
     Orchestrates the long-running fulfillment workflow (wave execution).

-    **UI (Next.js)**
     Provides a web interface and acts as a Backend-for-Frontend (BFF). It is also the
     single **Temporal client**: server actions / route handlers use the Temporal
     TypeScript SDK (`@temporalio/client`) to start workflows, send signals, and run
     queries. All Temporal credentials stay server-side.

Domains talk to each other through **Temporal Nexus**, never through each other's database or code. Each domain has its own
Temporal namespace and exposes a typed Nexus service; each operation is backed by a Standalone Activity. See
[docs/nexus-routing.md](docs/nexus-routing.md).

### Client, API, workers

- The **UI is the only Temporal client** — no backend app starts workflows. It starts
  them (and sends signals/queries/updates) via the Temporal TypeScript SDK, cross-language
  against the Java workers by workflow-type name.
- **`tempest-api`** is a single Spring Boot app that serves **all** CRUD (orders, items,
  waves, shipments) against one shared `tempest` database. It runs no Temporal.
- The **four workers** (`ims/oms/wms/sms-worker`) are standalone apps, each in its own namespace
  (`tempest-ims`, ...) polling its own task queue (`ims-tasks`, `oms-tasks`, `wms-tasks`, `sms-tasks`).
  The WMS worker runs the wave workflow; the other three serve their Nexus service through endpoints
  `tempest-ims`, `tempest-oms` and `tempest-sms`. Killing one worker stalls only that domain (the
  resilience demo) while the API stays up.
- Shared code is split into libraries: `tempest-common` (the `SecurityConfig` every Spring app loads),
  `tempest-domain` (entities, repositories, CRUD services), and `tempest-temporal` (Temporal client config
  and Nexus helpers; depended on by workers only).
- Nexus contracts are language-neutral schemas in `contracts/`. NexGen generates Java from each schema
  twice, once for the worker that handles it and once for the wave workflow that calls it, so the services
  share no contract code. See [docs/nexus-routing.md](docs/nexus-routing.md).

### Prerequisite: bring your own Temporal

Temporal is **not** run by this compose stack. You need:

- **Temporal Server 1.32 or newer** (Standalone Activities), with dynamic config **`activity.enableCallbacks=true`** (Nexus
  operations backed by Standalone Activities report their result through a callback).
- **Temporal CLI 1.10 or newer** for the dev server: `brew upgrade temporal`.

For local development, the dev server does all of that in one command:

```bash
temporal server start-dev --ip 0.0.0.0 --ui-port 8080 \
  --dynamic-config-value activity.enableCallbacks=true \
  --namespace tempest-wms --namespace tempest-ims --namespace tempest-oms --namespace tempest-sms
```

Then create the namespaces (if you didn't above) and the three Nexus endpoints, once:

```bash
./scripts/temporal-setup.sh
```

The containers reach Temporal at `host.docker.internal:7233`; set the UI's `TEMPORAL_UI_BASE_URL` to your Temporal Web UI.

---

## 📦 Repository Structure

```
.
├── tempest-api/       # Unified REST/CRUD API (Spring Boot)
├── ims-worker/        # IMS Temporal worker
├── oms-worker/        # OMS Temporal worker
├── wms-worker/        # WMS Temporal worker
├── sms-worker/        # SMS Temporal worker
├── tempest-common/    # SecurityConfig, loaded by every Spring app
├── tempest-domain/    # Shared entities, repositories, CRUD services
├── tempest-temporal/  # Shared Temporal client config + Nexus helpers (workers only)
├── contracts/         # Nexus service contracts (NexGen schemas)
├── ui/                # Next.js UI + BFF + Temporal client
├── docs/              # Architecture, Nexus routing, wave workflow, roadmap
├── scripts/           # temporal-setup.sh (namespaces + Nexus endpoints), generate-contracts.sh
├── build-all.sh       # Builds all modules in dependency order
└── docker-compose.yml
```

---

## 🔁 Core Workflows

### Order Intake (CRUD — not a workflow)

Order intake is a single-service operation (validate → persist → mark `AWAITING_WAVE`),
so it is a plain transactional `POST /orders` endpoint on `tempest-api`, **not** a Temporal
workflow. Fulfillment orchestration is triggered later when a wave is released.

### Order Fulfillment

-    Allocates inventory
-    Creates warehouse pick work
-    Waits for picking and packing
-    Creates shipment and label
-    Marks order as shipped

The wave workflow is **durable, retryable, and resumable**. See
[docs/wave-execution-workflow-deep-dive.md](docs/wave-execution-workflow-deep-dive.md).

---

## 🚀 Getting Started

### Prerequisites

-    **Docker & Docker Compose** — required for quick start
-    **Java 25 + Maven** — only needed for manual development (`.sdkmanrc` pins Temurin 25 for SDKMAN users)
-    **Node.js 18+** — only needed for manual UI development

---

### Quick Start (Docker)

The easiest way to run Tempest is with Docker Compose, which starts everything in containers:

```bash
./scripts/temporal-setup.sh   # once: Temporal namespaces + Nexus endpoints
docker compose up -d --build
```

This starts:
-    PostgreSQL database (single `tempest` DB)
-    `tempest-api` (unified REST/CRUD API)
-    Four Temporal workers (ims/oms/wms/sms)
-    Next.js UI

(Temporal itself is your own external cluster — see the prerequisite above.)

**Access points:**

| Service      | URL                      |
|--------------|--------------------------|
| UI           | http://localhost:3001    |
| API (CRUD)   | http://localhost:8081    |
| Temporal UI  | http://localhost:8080    (your external cluster) |

**Useful commands:**

```bash
docker compose ps                         # Check service health
docker compose logs -f <service>          # Tail logs (e.g., docker compose logs -f ims-worker)
docker compose down                       # Stop all services
docker compose down -v --remove-orphans   # Remove all containers and volumes (fresh start)
```

---

### Demonstrating Temporal Resilience

One of Tempest's key features is demonstrating how Temporal handles service failures. Try this:

1. Start a wave workflow in the UI
2. Stop a service mid-workflow:
   ```bash
   docker compose stop ims-worker
   ```
3. Watch the wave in the Temporal UI at http://localhost:8080 (namespace `tempest-wms`). Its call to IMS shows as a
   **pending Nexus operation**, and as **Blocked** once Nexus's circuit breaker opens after 5 failed attempts.
4. Restart the service:
   ```bash
   docker compose start ims-worker
   ```
5. Within about a minute the operation goes through and the wave carries on. A wave only fails if a service stays down
   longer than the 1-hour Nexus operation timeout.

Try `sms-worker` during rate shopping too: the FedEx rate fetch fails four times on purpose and succeeds on the fifth attempt.

---

### Manual Development

For active development, you may want to run services individually:

**1. Build the shared libraries:**

There are three shared libraries that must be built in dependency order:

```bash
cd tempest-common && mvn clean install -DskipTests && cd ..
cd tempest-domain && ./mvnw clean install -DskipTests && cd ..
cd tempest-temporal && ./mvnw clean install -DskipTests && cd ..
```

Or use `./build-all.sh` to build everything (libraries + applications) in one step.

**2. Create local configuration files:**

Each worker needs an `application-local.yml` for local development. These files are gitignored.

Create `ims-worker/src/main/resources/application-local.yml`:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/tempest
    username: your_postgres_user
    password: your_postgres_password

temporal:
  namespace: tempest-ims
  address: localhost:7233

logging:
  level:
    app.tempest.ims: DEBUG
```

Repeat for each worker (`oms-worker`, `wms-worker`, `sms-worker`), adjusting:
- Namespace: `tempest-oms`, `tempest-wms`, `tempest-sms`
- Logging package: `app.tempest.oms`, `app.tempest.wms`, `app.tempest.sms`

Every service uses the single shared `tempest` database, whose schema `tempest-api` migrates on startup.

**3. Start infrastructure:**

```bash
docker compose up -d postgres
```

Start Temporal separately, as in the prerequisite above, and run `./scripts/temporal-setup.sh` once.

**4. Run backend services:**

Start the API first (it runs Flyway migrations), then any workers you need:

```bash
cd tempest-api && ./mvnw spring-boot:run && cd ..
cd ims-worker && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local && cd ..
cd oms-worker && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local && cd ..
cd wms-worker && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local && cd ..
cd sms-worker && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local && cd ..
```

**5. Run the UI:**

```bash
cd ui
npm install
npm run dev
```

---

### Using Temporal CLI (Alternative)

If you prefer running Temporal locally via the CLI instead of Docker, you can use the `temporal` CLI tool:

**1. Install the Temporal CLI:**

```bash
# macOS (Homebrew)
brew install temporal

# Or download from: https://temporal.io/download
```

**2. Start a local Temporal dev server and create the Nexus endpoints:**

```bash
temporal server start-dev \
  --dynamic-config-value activity.enableCallbacks=true \
  --namespace tempest-wms --namespace tempest-ims --namespace tempest-oms --namespace tempest-sms
./scripts/temporal-setup.sh
```

This starts Temporal on `localhost:7233` with the UI at `http://localhost:8233`.

**3. Start just the database:**

```bash
docker compose up -d postgres
```

**4. Run the backend services** pointing to your local Temporal:

```bash
cd tempest-api && ./mvnw spring-boot:run && cd ..
cd ims-worker && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local && cd ..
cd oms-worker && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local && cd ..
cd wms-worker && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local && cd ..
cd sms-worker && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local && cd ..
```

**Note:** When using the Temporal CLI, the UI is available at port `8233` instead of `8080`.

---

## ⚙️ Configuration

All services use standard Spring Boot configuration:

-    `application.yml` contains safe defaults
-    Sensitive values (DB passwords, Temporal credentials, etc.) are supplied via environment variables
-    Local-only overrides can be placed in `application-local.yml` (ignored by Git, see Manual Development above)

---

## 🔐 Security

-    No secrets are committed to the repository
-    Services are designed to support JWT/OAuth2 for API security
-    Temporal credentials are kept server-side only

---

## 🧪 Status

This project is an **MVP** and under active development. Much of the fulfillment flow is simulated today (inventory is never
checked, pick tasks aren't persisted, carrier rates and labels are fake, auth is mocked).
[docs/ROADMAP.md](docs/ROADMAP.md) lays out, phase by phase, how each stub becomes a working warehouse management system.

---

## 📄 License

MIT (or specify another license if desired)