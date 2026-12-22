"use client";

import { useWorkflowPolling } from "@/hooks/use-polling";
import { WorkflowStatusCard } from "@/components/shared";
import { getOrderWorkflowStatus } from "@/app/actions/orders";

/** Once an order reaches one of these statuses it will not change again, so there is nothing left to poll for. */
const TERMINAL_ORDER_STATUSES = ["SHIPPED", "DELIVERED", "CANCELLED", "FAILED"];

const POLL_INTERVAL_MS = 2000;

interface OrderDetailClientProps {
  orderId: number;
  workflowId?: string;
  initialStatus: string;
}

/**
 * Client-side workflow status card for the order detail page. It starts from the status the server rendered and polls for updates
 * while the order is still moving through its lifecycle.
 */
export function OrderDetailClient({ workflowId, initialStatus }: OrderDetailClientProps) {
  const startedInTerminalStatus = TERMINAL_ORDER_STATUSES.includes(initialStatus);

  const shouldPoll = !!workflowId && !startedInTerminalStatus;

  // Falls back to the server-rendered status whenever there is no workflow to ask or the lookup fails.
  const fetchStatus = async () => {
    if (!workflowId) {
      return { status: initialStatus };
    }

    const result = await getOrderWorkflowStatus(workflowId);

    if (result.success && result.data) {
      return result.data;
    }

    return { status: initialStatus };
  };

  const { data, isPolling } = useWorkflowPolling(fetchStatus, {
    enabled: shouldPoll,
    intervalMs: POLL_INTERVAL_MS,
  });

  const status = data?.status ?? initialStatus;
  const currentStep = data?.currentStep;
  const blockingReason = data?.blockingReason;

  const isStillPolling = isPolling && !TERMINAL_ORDER_STATUSES.includes(status);

  return (
    <WorkflowStatusCard
      workflowId={workflowId}
      status={status}
      currentStep={currentStep}
      blockingReason={blockingReason}
      isPolling={isStillPolling}
    />
  );
}
