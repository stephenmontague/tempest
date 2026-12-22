"use client";

import { type RefObject, useCallback, useEffect, useRef, useState, useTransition } from "react";

const DEFAULT_POLLING_INTERVAL_MS = 3000;
const WORKFLOW_POLLING_INTERVAL_MS = 2000;

/** Workflow statuses after which there is nothing more to poll for. */
const TERMINAL_WORKFLOW_STATUSES = ["COMPLETED", "CANCELLED", "FAILED"];

/** The status snapshot a workflow status endpoint returns. */
type WorkflowStatusSnapshot = { status: string; currentStep?: string; blockingReason?: string | null };

function clearPollingInterval(intervalRef: RefObject<NodeJS.Timeout | null>) {
  if (intervalRef.current) {
    clearInterval(intervalRef.current);
    intervalRef.current = null;
  }
}

function toError(thrown: unknown): Error {
  if (thrown instanceof Error) {
    return thrown;
  }

  return new Error(String(thrown));
}

interface UsePollingOptions<T> {
  /** The async function to fetch data */
  fetcher: () => Promise<T>;
  /** Polling interval in milliseconds (default: 3000) */
  intervalMs?: number;
  /** Whether polling is enabled (default: true) */
  enabled?: boolean;
  /** Function to determine if polling should stop based on data */
  shouldStop?: (data: T) => boolean;
  /** Callback when data is fetched */
  onData?: (data: T) => void;
  /** Callback when an error occurs */
  onError?: (error: Error) => void;
}

interface UsePollingResult<T> {
  /** The latest fetched data */
  data: T | null;
  /** Whether a fetch is currently in progress */
  isLoading: boolean;
  /** Whether polling is actively running */
  isPolling: boolean;
  /** Any error that occurred during fetching */
  error: Error | null;
  /** Manually trigger a refresh */
  refresh: () => void;
  /** Start polling */
  start: () => void;
  /** Stop polling */
  stop: () => void;
}

/**
 * Hook for polling data at regular intervals.
 * Automatically pauses when the tab is not visible.
 * Integrates with React's useTransition for non-blocking updates.
 */
export function usePolling<T>({
  fetcher,
  intervalMs = DEFAULT_POLLING_INTERVAL_MS,
  enabled = true,
  shouldStop,
  onData,
  onError,
}: UsePollingOptions<T>): UsePollingResult<T> {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<Error | null>(null);
  const [isPolling, setIsPolling] = useState(false);
  const [isPending, startTransition] = useTransition();

  const intervalRef = useRef<NodeJS.Timeout | null>(null);
  const isVisibleRef = useRef(true);
  const isMountedRef = useRef(true);

  // Store fetcher and callbacks in refs to avoid dependency issues
  const fetcherRef = useRef(fetcher);
  const shouldStopRef = useRef(shouldStop);
  const onDataRef = useRef(onData);
  const onErrorRef = useRef(onError);

  useEffect(() => {
    fetcherRef.current = fetcher;
    shouldStopRef.current = shouldStop;
    onDataRef.current = onData;
    onErrorRef.current = onError;
  });

  const fetchData = useCallback(async () => {
    if (!isMountedRef.current || !isVisibleRef.current) {
      return;
    }

    try {
      const result = await fetcherRef.current();

      if (!isMountedRef.current) {
        return;
      }

      startTransition(() => {
        setData(result);
        setError(null);
        onDataRef.current?.(result);

        if (shouldStopRef.current?.(result)) {
          setIsPolling(false);

          clearPollingInterval(intervalRef);
        }
      });
    } catch (err) {
      if (!isMountedRef.current) {
        return;
      }

      const error = toError(err);

      setError(error);
      onErrorRef.current?.(error);
    }
  }, []);

  const stopPolling = useCallback(() => {
    clearPollingInterval(intervalRef);

    setIsPolling(false);
  }, []);

  // Fetch immediately, then on every tick while the tab is visible.
  const startPolling = useCallback(() => {
    clearPollingInterval(intervalRef);

    setIsPolling(true);

    fetchData();

    intervalRef.current = setInterval(() => {
      if (isVisibleRef.current) {
        fetchData();
      }
    }, intervalMs);
  }, [fetchData, intervalMs]);

  const refresh = useCallback(() => {
    fetchData();
  }, [fetchData]);

  // Polling pauses while the tab is hidden; catch up with an immediate fetch when it becomes visible again.
  useEffect(() => {
    const handleVisibilityChange = () => {
      isVisibleRef.current = document.visibilityState === "visible";

      if (isVisibleRef.current && isPolling) {
        fetchData();
      }
    };

    document.addEventListener("visibilitychange", handleVisibilityChange);

    return () => {
      document.removeEventListener("visibilitychange", handleVisibilityChange);
    };
  }, [isPolling, fetchData]);

  // Deliberately depends only on enabled and intervalMs, so polling restarts on those changes and not on every new callback identity.
  useEffect(() => {
    if (enabled) {
      startPolling();
    } else {
      stopPolling();
    }

    return () => {
      clearPollingInterval(intervalRef);
    };
  }, [enabled, intervalMs]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    isMountedRef.current = true;

    return () => {
      isMountedRef.current = false;

      clearPollingInterval(intervalRef);
    };
  }, []);

  return {
    data,
    isLoading: isPending,
    isPolling,
    error,
    refresh,
    start: startPolling,
    stop: stopPolling,
  };
}

/**
 * Hook for polling workflow status.
 * Automatically stops when workflow reaches a terminal state.
 */
export function useWorkflowPolling(
  fetchStatus: () => Promise<WorkflowStatusSnapshot>,
  options?: Omit<UsePollingOptions<WorkflowStatusSnapshot>, "fetcher" | "shouldStop">,
) {
  return usePolling({
    ...options,
    fetcher: fetchStatus,
    shouldStop: (data) => TERMINAL_WORKFLOW_STATUSES.includes(data.status),
    intervalMs: options?.intervalMs ?? WORKFLOW_POLLING_INTERVAL_MS,
  });
}
