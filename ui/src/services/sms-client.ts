import { BaseServiceClient } from "./base-client";

/**
 * Shipment entity from tempest-api.
 */
export interface Shipment {
  id: number;
  tenantId: string;
  orderId: number;
  facilityId: number;
  carrier: string;
  serviceLevel: string;
  trackingNumber?: string;
  status: string;
  labelUrl?: string;
  shippedAt?: string;
  deliveredAt?: string;
  createdByUserId?: string;
  updatedByUserId?: string;
  createdAt: string;
  updatedAt: string;
}

/**
 * Parcel entity from tempest-api.
 */
export interface Parcel {
  id: number;
  tenantId: string;
  shipmentId: number;
  trackingNumber?: string;
  weightOz?: number;
  lengthIn?: number;
  widthIn?: number;
  heightIn?: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateShipmentRequest {
  orderId: number;
  facilityId: number;
  carrier: string;
  serviceLevel: string;
}

/**
 * SMS (Shipping Management System) client for the shipment endpoints of tempest-api.
 * Used server-side only - never expose to browser.
 */
export class SmsClient extends BaseServiceClient {
  constructor() {
    const baseUrl = process.env.SMS_URL;

    if (!baseUrl) {
      throw new Error("SMS_URL environment variable is not set");
    }

    super(baseUrl);
  }

  async getShipments(): Promise<Shipment[]> {
    return this.get<Shipment[]>("/shipments");
  }

  async getShipmentsByStatus(status: string): Promise<Shipment[]> {
    return this.get<Shipment[]>(`/shipments?status=${encodeURIComponent(status)}`);
  }

  async getShipment(id: number): Promise<Shipment> {
    return this.get<Shipment>(`/shipments/${id}`);
  }

  async createShipment(request: CreateShipmentRequest): Promise<Shipment> {
    return this.post<Shipment, CreateShipmentRequest>("/shipments", request);
  }

  async getShipmentsByOrder(orderId: number): Promise<Shipment[]> {
    return this.get<Shipment[]>(`/orders/${orderId}/shipments`);
  }

  async getParcels(shipmentId: number): Promise<Parcel[]> {
    return this.get<Parcel[]>(`/shipments/${shipmentId}/parcels`);
  }

  /**
   * Shipment counts by status, for the dashboard.
   */
  async getShipmentCounts(): Promise<Record<string, number>> {
    return this.get<Record<string, number>>("/shipments/counts");
  }
}

let smsClient: SmsClient | null = null;

export function getSmsClient(): SmsClient {
  if (!smsClient) {
    smsClient = new SmsClient();
  }

  return smsClient;
}
