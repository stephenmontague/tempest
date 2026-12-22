import "server-only";

import { Client, Connection } from "@temporalio/client";

/**
 * Server-only Temporal client for the Next.js BFF.
 *
 * The UI is the single Temporal *client* tier: it starts workflows, sends signals, and runs queries against Temporal directly. Workers
 * stay in Java, so workflows are started cross-language by their *type-name string* (the Java @WorkflowInterface simple name) on the WMS
 * task queue.
 *
 * Connection auth mirrors the Java TemporalConfig (local / API-key / mTLS). This module must never be imported into client components;
 * `server-only` enforces it.
 */

const DEFAULT_ADDRESS = "localhost:7233";
const DEFAULT_TEMPORAL_UI_BASE_URL = "http://localhost:8080";

/** The WMS namespace, where the wave workflow lives. IMS, OMS and SMS each have their own namespace behind Nexus. */
const DEFAULT_NAMESPACE = "tempest-wms";

/**
 * The only task queue the UI starts workflows on. Must match `TASK_QUEUE` in wms-worker's `TemporalWorkerConfig`. The other services
 * are reached by the wave workflow through Nexus, so the UI never needs their queue names.
 */
export const WMS_TASK_QUEUE = "wms-tasks";

/**
 * Workflow contracts. `type` must exactly match the Java @WorkflowInterface simple name; `taskQueue` is the worker that
 * registers it; `workflowId` is the id convention (kept stable so existing links keep working).
 */
export const WORKFLOW = {
  waveExecution: {
    type: "WaveExecutionWorkflow",
    taskQueue: WMS_TASK_QUEUE,
    workflowId: (waveId: number | string) => `wave-execution-${waveId}`,
  },
} as const;

function namespace(): string {
  return process.env.TEMPORAL_NAMESPACE ?? DEFAULT_NAMESPACE;
}

/**
 * Opens a connection using whichever auth the environment provides: an API key, an mTLS cert/key pair, or nothing (local dev).
 */
async function connectToTemporal(): Promise<Connection> {
  const address = process.env.TEMPORAL_ADDRESS ?? DEFAULT_ADDRESS;
  const apiKey = process.env.TEMPORAL_API_KEY;
  const tlsCert = process.env.TEMPORAL_TLS_CERT;
  const tlsKey = process.env.TEMPORAL_TLS_KEY;

  if (apiKey) {
    // API-key auth (Temporal Cloud): TLS + Bearer API key.
    return Connection.connect({ address, tls: true, apiKey });
  }

  if (tlsCert && tlsKey) {
    // mTLS auth (Temporal Cloud): client cert + key (PEM strings).
    return Connection.connect({
      address,
      tls: {
        clientCertPair: {
          crt: Buffer.from(tlsCert),
          key: Buffer.from(tlsKey),
        },
      },
    });
  }

  // Local development: no auth.
  return Connection.connect({ address });
}

async function createClient(): Promise<Client> {
  const connection = await connectToTemporal();

  return new Client({ connection, namespace: namespace() });
}

/** One shared client per server process, created lazily on first use. */
let clientPromise: Promise<Client> | null = null;

/**
 * Returns a memoized Temporal client. If the first connection attempt fails the cache is cleared so a later request can retry.
 */
export function getTemporalClient(): Promise<Client> {
  if (!clientPromise) {
    clientPromise = createClient().catch((connectionError) => {
      clientPromise = null;

      throw connectionError;
    });
  }

  return clientPromise;
}

/**
 * Namespace-correct Temporal UI deep link for a workflow (uses the configured namespace, not a hardcoded `default`).
 */
export function temporalUiUrl(workflowId: string): string {
  const temporalUiBaseUrl = process.env.TEMPORAL_UI_BASE_URL ?? DEFAULT_TEMPORAL_UI_BASE_URL;

  return `${temporalUiBaseUrl}/namespaces/${namespace()}/workflows/${encodeURIComponent(workflowId)}`;
}
