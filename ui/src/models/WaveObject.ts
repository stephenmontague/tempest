import { Wave } from "@/services/wms-client";

export const WaveStatus = {
  CREATED: "CREATED",
  RELEASED: "RELEASED",
  IN_PROGRESS: "IN_PROGRESS",
  COMPLETED: "COMPLETED",
  CANCELLED: "CANCELLED",
  FAILED: "FAILED",
} as const;

export type WaveStatusType = (typeof WaveStatus)[keyof typeof WaveStatus];

/**
 * Domain object for Wave.
 * Encapsulates business logic and derived properties.
 */
export class WaveObject {
  readonly id: number;
  readonly tenantId: string;
  readonly facilityId: number;
  readonly waveNumber: string;
  readonly status: WaveStatusType;
  readonly orderIds: number[];
  readonly workflowId?: string;
  readonly createdByUserId?: string;
  readonly createdAt: Date;
  readonly updatedAt: Date;

  private constructor(data: Wave) {
    this.id = data.id;
    this.tenantId = data.tenantId;
    this.facilityId = data.facilityId;
    this.waveNumber = data.waveNumber;
    this.status = data.status as WaveStatusType;
    this.orderIds = data.orderIds ?? [];
    this.workflowId = data.workflowId;
    this.createdByUserId = data.createdByUserId;
    this.createdAt = new Date(data.createdAt);
    this.updatedAt = new Date(data.updatedAt);
  }

  static fromJSON(data: Wave): WaveObject {
    return new WaveObject(data);
  }

  canRelease(): boolean {
    return this.status === WaveStatus.CREATED && this.orderIds.length > 0;
  }

  canSignalPicks(): boolean {
    return this.status === WaveStatus.RELEASED || this.status === WaveStatus.IN_PROGRESS;
  }

  canSignalPacks(): boolean {
    return this.status === WaveStatus.IN_PROGRESS;
  }

  canCancel(): boolean {
    return this.status !== WaveStatus.COMPLETED && this.status !== WaveStatus.CANCELLED;
  }

  isTerminal(): boolean {
    return this.status === WaveStatus.COMPLETED || this.status === WaveStatus.CANCELLED || this.status === WaveStatus.FAILED;
  }

  isActive(): boolean {
    return this.status === WaveStatus.RELEASED || this.status === WaveStatus.IN_PROGRESS;
  }

  hasActiveWorkflow(): boolean {
    return !!this.workflowId && !this.isTerminal();
  }

  getOrderCount(): number {
    return this.orderIds.length;
  }

  isEmpty(): boolean {
    return this.orderIds.length === 0;
  }

  /**
   * The wave's workflow id, or the id it will get once released. Mirrors `WORKFLOW.waveExecution.workflowId` in temporal-client,
   * which is server-only, so models do not import it.
   */
  getWorkflowIdDisplay(): string {
    return this.workflowId ?? `wave-execution-${this.id}`;
  }
}
