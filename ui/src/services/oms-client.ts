import { BaseServiceClient } from "./base-client";

/**
 * Order entity from tempest-api.
 */
export interface Order {
  id: number;
  tenantId: string;
  externalOrderId: string;
  status: string;
  customerEmail?: string;
  customerName?: string;
  shippingAddressLine1?: string;
  shippingAddressLine2?: string;
  shippingCity?: string;
  shippingState?: string;
  shippingPostalCode?: string;
  shippingCountry?: string;
  workflowId?: string;
  createdByUserId?: string;
  updatedByUserId?: string;
  createdAt: string;
  updatedAt: string;
}

/**
 * Order line entity from tempest-api.
 */
export interface OrderLine {
  id: number;
  tenantId: string;
  orderId: number;
  sku: string;
  quantity: number;
  unitPrice?: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateOrderRequest {
  externalOrderId: string;
  customerEmail?: string;
  customerName?: string;
  shippingAddressLine1?: string;
  shippingAddressLine2?: string;
  shippingCity?: string;
  shippingState?: string;
  shippingPostalCode?: string;
  shippingCountry?: string;
  lines: CreateOrderLineRequest[];
}

export interface CreateOrderLineRequest {
  sku: string;
  quantity: number;
  unitPrice?: number;
}

export interface CreateOrderResponse {
  orderId: number;
  status: string;
  externalOrderId: string;
}

export interface WorkflowStatus {
  status: string;
  currentStep?: string;
  blockingReason?: string | null;
}

/**
 * OMS (Order Management System) client for the order endpoints of tempest-api.
 * Used server-side only - never expose to browser.
 */
export class OmsClient extends BaseServiceClient {
  constructor() {
    const baseUrl = process.env.OMS_URL;

    if (!baseUrl) {
      throw new Error("OMS_URL environment variable is not set");
    }

    super(baseUrl);
  }

  async getOrders(): Promise<Order[]> {
    return this.get<Order[]>("/orders");
  }

  async getOrdersByStatus(status: string): Promise<Order[]> {
    return this.get<Order[]>(`/orders?status=${encodeURIComponent(status)}`);
  }

  async getOrdersBySku(sku: string): Promise<Order[]> {
    return this.get<Order[]>(`/orders?sku=${encodeURIComponent(sku)}`);
  }

  async getOrder(id: number): Promise<Order> {
    return this.get<Order>(`/orders/${id}`);
  }

  /**
   * Create a new order with a plain `POST /orders` CRUD call. No workflow is started; the response is the created order.
   */
  async createOrder(request: CreateOrderRequest): Promise<CreateOrderResponse> {
    return this.post<CreateOrderResponse, CreateOrderRequest>("/orders", request);
  }

  async getOrderLines(orderId: number): Promise<OrderLine[]> {
    return this.get<OrderLine[]>(`/orders/${orderId}/lines`);
  }

  async getOrderWorkflowStatus(workflowId: string): Promise<WorkflowStatus> {
    return this.get<WorkflowStatus>(`/workflows/${workflowId}/status`);
  }

  async cancelOrder(orderId: number, reason: string): Promise<void> {
    return this.post<void, { reason: string }>(`/orders/${orderId}/cancel`, { reason });
  }

  /**
   * Order counts by status, for the dashboard.
   */
  async getOrderCounts(): Promise<Record<string, number>> {
    return this.get<Record<string, number>>("/orders/counts");
  }
}

let omsClient: OmsClient | null = null;

export function getOmsClient(): OmsClient {
  if (!omsClient) {
    omsClient = new OmsClient();
  }

  return omsClient;
}
