import { BaseServiceClient } from "./base-client";

/**
 * Item entity from tempest-api.
 */
export interface Item {
  id: number;
  tenantId: string;
  sku: string;
  name: string;
  description?: string;
  active: boolean;
  createdByUserId?: string;
  updatedByUserId?: string;
  createdAt: string;
  updatedAt: string;
}

export interface CreateItemRequest {
  sku: string;
  name: string;
  description?: string;
}

/**
 * IMS (Inventory Management System) client for the item endpoints of tempest-api.
 * Used server-side only - never expose to browser.
 */
export class ImsClient extends BaseServiceClient {
  constructor() {
    const baseUrl = process.env.IMS_URL;

    if (!baseUrl) {
      throw new Error("IMS_URL environment variable is not set");
    }

    super(baseUrl);
  }

  async getItems(): Promise<Item[]> {
    return this.get<Item[]>("/items");
  }

  async getActiveItems(): Promise<Item[]> {
    return this.get<Item[]>("/items?active=true");
  }

  async getItem(id: number): Promise<Item> {
    return this.get<Item>(`/items/${id}`);
  }

  async getItemBySku(sku: string): Promise<Item | null> {
    try {
      return await this.get<Item>(`/items/sku/${encodeURIComponent(sku)}`);
    } catch {
      return null;
    }
  }

  async createItem(request: CreateItemRequest): Promise<Item> {
    return this.post<Item, CreateItemRequest>("/items", request);
  }

  async updateItem(id: number, request: Partial<CreateItemRequest>): Promise<Item> {
    return this.put<Item, Partial<CreateItemRequest>>(`/items/${id}`, request);
  }

  /**
   * Soft delete: the item is set inactive, not removed.
   */
  async deleteItem(id: number): Promise<void> {
    return this.delete<void>(`/items/${id}`);
  }

  /**
   * Total and active item counts, for the dashboard.
   */
  async getItemCount(): Promise<{ total: number; active: number }> {
    return this.get<{ total: number; active: number }>("/items/count");
  }

  /**
   * Search items by SKU prefix for the item autocomplete. Returns only active items matching the query.
   */
  async searchItems(query: string): Promise<Item[]> {
    const encodedQuery = encodeURIComponent(query);

    return this.get<Item[]>(`/items/search?q=${encodedQuery}`);
  }
}

let imsClient: ImsClient | null = null;

export function getImsClient(): ImsClient {
  if (!imsClient) {
    imsClient = new ImsClient();
  }

  return imsClient;
}
