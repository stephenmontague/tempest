import { Shipment, Parcel } from "@/services/sms-client";

export const ShipmentStatus = {
  PENDING: "PENDING",
  LABEL_CREATED: "LABEL_CREATED",
  IN_TRANSIT: "IN_TRANSIT",
  DELIVERED: "DELIVERED",
  FAILED: "FAILED",
} as const;

export type ShipmentStatusType = (typeof ShipmentStatus)[keyof typeof ShipmentStatus];

/**
 * Domain object for Shipment.
 * Encapsulates business logic and derived properties.
 */
export class ShipmentObject {
  readonly id: number;
  readonly tenantId: string;
  readonly orderId: number;
  readonly facilityId: number;
  readonly carrier: string;
  readonly serviceLevel: string;
  readonly trackingNumber?: string;
  readonly status: ShipmentStatusType;
  readonly labelUrl?: string;
  readonly shippedAt?: Date;
  readonly deliveredAt?: Date;
  readonly createdByUserId?: string;
  readonly updatedByUserId?: string;
  readonly createdAt: Date;
  readonly updatedAt: Date;
  readonly parcels: Parcel[];

  private constructor(data: Shipment, parcels: Parcel[] = []) {
    this.id = data.id;
    this.tenantId = data.tenantId;
    this.orderId = data.orderId;
    this.facilityId = data.facilityId;
    this.carrier = data.carrier;
    this.serviceLevel = data.serviceLevel;
    this.trackingNumber = data.trackingNumber;
    this.status = data.status as ShipmentStatusType;
    this.labelUrl = data.labelUrl;
    this.shippedAt = data.shippedAt ? new Date(data.shippedAt) : undefined;
    this.deliveredAt = data.deliveredAt ? new Date(data.deliveredAt) : undefined;
    this.createdByUserId = data.createdByUserId;
    this.updatedByUserId = data.updatedByUserId;
    this.createdAt = new Date(data.createdAt);
    this.updatedAt = new Date(data.updatedAt);
    this.parcels = parcels;
  }

  static fromJSON(data: Shipment, parcels: Parcel[] = []): ShipmentObject {
    return new ShipmentObject(data, parcels);
  }

  isShipped(): boolean {
    return !!this.shippedAt;
  }

  isDelivered(): boolean {
    return this.status === ShipmentStatus.DELIVERED;
  }

  isInTransit(): boolean {
    return this.status === ShipmentStatus.IN_TRANSIT;
  }

  isTerminal(): boolean {
    return this.status === ShipmentStatus.DELIVERED || this.status === ShipmentStatus.FAILED;
  }

  hasTracking(): boolean {
    return !!this.trackingNumber;
  }

  hasLabel(): boolean {
    return !!this.labelUrl;
  }

  getCarrierDisplay(): string {
    return `${this.carrier} ${this.serviceLevel}`;
  }

  getTrackingUrl(): string | null {
    if (!this.trackingNumber) {
      return null;
    }

    const carrierUrls: Record<string, string> = {
      UPS: `https://www.ups.com/track?tracknum=${this.trackingNumber}`,
      FEDEX: `https://www.fedex.com/fedextrack/?trknbr=${this.trackingNumber}`,
      USPS: `https://tools.usps.com/go/TrackConfirmAction?tLabels=${this.trackingNumber}`,
      DHL: `https://www.dhl.com/en/express/tracking.html?AWB=${this.trackingNumber}`,
    };

    return carrierUrls[this.carrier.toUpperCase()] ?? null;
  }

  getParcelCount(): number {
    return this.parcels.length;
  }

  getTotalWeight(): number | null {
    if (this.parcels.some((p) => p.weightOz == null)) {
      return null;
    }

    return this.parcels.reduce((sum, p) => sum + (p.weightOz ?? 0), 0);
  }

  getTransitDays(): number | null {
    if (!this.shippedAt || !this.deliveredAt) {
      return null;
    }

    const diffMs = this.deliveredAt.getTime() - this.shippedAt.getTime();

    return Math.ceil(diffMs / (1000 * 60 * 60 * 24));
  }
}
