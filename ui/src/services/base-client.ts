/**
 * Base client for REST calls to tempest-api. Every service client (OMS, IMS, SMS, WMS) extends this class; they all point at the same
 * tempest-api app.
 *
 * Note: Currently configured without authentication for demo mode.
 */

export interface ServiceError {
  status: number;
  error: string;
  message: string;
}

export class ServiceClientError extends Error {
  constructor(
    public status: number,
    public error: string,
    message: string,
  ) {
    super(message);
    this.name = "ServiceClientError";
  }
}

export abstract class BaseServiceClient {
  protected readonly baseUrl: string;

  constructor(baseUrl: string) {
    this.baseUrl = baseUrl;
  }

  protected async get<T>(path: string): Promise<T> {
    const response = await fetch(`${this.baseUrl}${path}`, {
      method: "GET",
      headers: this.createHeaders(),
    });

    return this.handleResponse<T>(response);
  }

  protected async post<T, B = unknown>(path: string, body?: B): Promise<T> {
    const response = await fetch(`${this.baseUrl}${path}`, {
      method: "POST",
      headers: this.createHeaders(),
      body: body ? JSON.stringify(body) : undefined,
    });

    return this.handleResponse<T>(response);
  }

  protected async put<T, B = unknown>(path: string, body?: B): Promise<T> {
    const response = await fetch(`${this.baseUrl}${path}`, {
      method: "PUT",
      headers: this.createHeaders(),
      body: body ? JSON.stringify(body) : undefined,
    });

    return this.handleResponse<T>(response);
  }

  protected async delete<T>(path: string): Promise<T> {
    const response = await fetch(`${this.baseUrl}${path}`, {
      method: "DELETE",
      headers: this.createHeaders(),
    });

    return this.handleResponse<T>(response);
  }

  /**
   * No authentication in demo mode, so no Authorization header.
   */
  private createHeaders(): HeadersInit {
    return {
      "Content-Type": "application/json",
    };
  }

  private async handleResponse<T>(response: Response): Promise<T> {
    if (!response.ok) {
      let errorData: ServiceError;

      try {
        errorData = await response.json();
      } catch {
        errorData = {
          status: response.status,
          error: response.statusText,
          message: "An unexpected error occurred",
        };
      }

      throw new ServiceClientError(response.status, errorData.error, errorData.message);
    }

    if (response.status === 204) {
      return undefined as T;
    }

    const contentLength = response.headers.get("content-length");
    const contentType = response.headers.get("content-type");

    if (contentLength === "0" || !contentType?.includes("application/json")) {
      return undefined as T;
    }

    // Content-Length can be missing on chunked responses, so the body itself can still be empty.
    const text = await response.text();

    if (!text || text.trim() === "") {
      return undefined as T;
    }

    return JSON.parse(text) as T;
  }
}
