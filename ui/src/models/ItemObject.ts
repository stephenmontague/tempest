import { Item } from "@/services/ims-client";

/**
 * Domain object for Item.
 * Encapsulates business logic and derived properties.
 */
export class ItemObject {
  readonly id: number;
  readonly tenantId: string;
  readonly sku: string;
  readonly name: string;
  readonly description?: string;
  readonly active: boolean;
  readonly createdByUserId?: string;
  readonly updatedByUserId?: string;
  readonly createdAt: Date;
  readonly updatedAt: Date;

  private constructor(data: Item) {
    this.id = data.id;
    this.tenantId = data.tenantId;
    this.sku = data.sku;
    this.name = data.name;
    this.description = data.description;
    this.active = data.active;
    this.createdByUserId = data.createdByUserId;
    this.updatedByUserId = data.updatedByUserId;
    this.createdAt = new Date(data.createdAt);
    this.updatedAt = new Date(data.updatedAt);
  }

  static fromJSON(data: Item): ItemObject {
    return new ItemObject(data);
  }

  isActive(): boolean {
    return this.active;
  }

  isOrderable(): boolean {
    return this.active;
  }

  canEdit(): boolean {
    return true;
  }

  canDeactivate(): boolean {
    return this.active;
  }

  canActivate(): boolean {
    return !this.active;
  }

  getDisplayLabel(): string {
    return `${this.sku} - ${this.name}`;
  }

  getStatusLabel(): string {
    return this.active ? "Active" : "Inactive";
  }

  hasDescription(): boolean {
    if (!this.description) {
      return false;
    }

    return this.description.trim().length > 0;
  }
}
