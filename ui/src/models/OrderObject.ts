import { Order, OrderLine } from "@/services/oms-client";

export const OrderStatus = {
  CREATED: "CREATED",
  AWAITING_WAVE: "AWAITING_WAVE",
  RESERVED: "RESERVED",
  PICKING: "PICKING",
  PICKED: "PICKED",
  PACKING: "PACKING",
  PACKED: "PACKED",
  SHIPPED: "SHIPPED",
  DELIVERED: "DELIVERED",
  CANCELLED: "CANCELLED",
  FAILED: "FAILED",
} as const;

export type OrderStatusType = (typeof OrderStatus)[keyof typeof OrderStatus];

/** Statuses an order never leaves. */
const TERMINAL_STATUSES: OrderStatusType[] = [OrderStatus.SHIPPED, OrderStatus.DELIVERED, OrderStatus.CANCELLED, OrderStatus.FAILED];

/** Statuses between inventory reservation and shipping, while the warehouse is working the order. */
const FULFILLMENT_STATUSES: OrderStatusType[] = [
  OrderStatus.RESERVED,
  OrderStatus.PICKING,
  OrderStatus.PICKED,
  OrderStatus.PACKING,
  OrderStatus.PACKED,
];

/**
 * Domain object for Order.
 * Encapsulates business logic and derived properties.
 */
export class OrderObject {
  readonly id: number;
  readonly tenantId: string;
  readonly externalOrderId: string;
  readonly status: OrderStatusType;
  readonly customerEmail?: string;
  readonly customerName?: string;
  readonly shippingAddressLine1?: string;
  readonly shippingAddressLine2?: string;
  readonly shippingCity?: string;
  readonly shippingState?: string;
  readonly shippingPostalCode?: string;
  readonly shippingCountry?: string;
  readonly workflowId?: string;
  readonly createdByUserId?: string;
  readonly updatedByUserId?: string;
  readonly createdAt: Date;
  readonly updatedAt: Date;
  readonly lines: OrderLine[];

  private constructor(data: Order, lines: OrderLine[] = []) {
    this.id = data.id;
    this.tenantId = data.tenantId;
    this.externalOrderId = data.externalOrderId;
    this.status = data.status as OrderStatusType;
    this.customerEmail = data.customerEmail;
    this.customerName = data.customerName;
    this.shippingAddressLine1 = data.shippingAddressLine1;
    this.shippingAddressLine2 = data.shippingAddressLine2;
    this.shippingCity = data.shippingCity;
    this.shippingState = data.shippingState;
    this.shippingPostalCode = data.shippingPostalCode;
    this.shippingCountry = data.shippingCountry;
    this.workflowId = data.workflowId;
    this.createdByUserId = data.createdByUserId;
    this.updatedByUserId = data.updatedByUserId;
    this.createdAt = new Date(data.createdAt);
    this.updatedAt = new Date(data.updatedAt);
    this.lines = lines;
  }

  static fromJSON(data: Order, lines: OrderLine[] = []): OrderObject {
    return new OrderObject(data, lines);
  }

  isEditable(): boolean {
    return this.status === OrderStatus.CREATED;
  }

  /**
   * An order can be cancelled until it reaches a terminal status.
   */
  canCancel(): boolean {
    return !this.isTerminal();
  }

  isTerminal(): boolean {
    return TERMINAL_STATUSES.includes(this.status);
  }

  isAwaitingWave(): boolean {
    return this.status === OrderStatus.AWAITING_WAVE;
  }

  isInFulfillment(): boolean {
    return FULFILLMENT_STATUSES.includes(this.status);
  }

  hasActiveWorkflow(): boolean {
    return !!this.workflowId && !this.isTerminal();
  }

  /**
   * The shipping address as lines joined by newlines (street, street 2, "city, state, zip", country), skipping empty parts.
   * Returns null when there is no address at all.
   */
  getFormattedAddress(): string | null {
    const parts: string[] = [];

    if (this.shippingAddressLine1) {
      parts.push(this.shippingAddressLine1);
    }

    if (this.shippingAddressLine2) {
      parts.push(this.shippingAddressLine2);
    }

    const cityStateZip = [this.shippingCity, this.shippingState, this.shippingPostalCode].filter(Boolean).join(", ");

    if (cityStateZip) {
      parts.push(cityStateZip);
    }

    if (this.shippingCountry) {
      parts.push(this.shippingCountry);
    }

    if (parts.length === 0) {
      return null;
    }

    return parts.join("\n");
  }

  getTotalQuantity(): number {
    return this.lines.reduce((sum, line) => sum + line.quantity, 0);
  }

  /**
   * Sum of unit price times quantity across all lines. Returns null if any line has no unit price, since the total would be wrong.
   */
  getTotalValue(): number | null {
    let totalValue = 0;

    for (const line of this.lines) {
      if (line.unitPrice == null) {
        return null;
      }

      totalValue += line.unitPrice * line.quantity;
    }

    return totalValue;
  }

  getCustomerDisplayName(): string {
    return this.customerName || this.customerEmail || "Unknown Customer";
  }
}
