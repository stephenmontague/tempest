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

type HttpMethod = "GET" | "POST" | "PUT" | "DELETE";

const HTTP_NO_CONTENT = 204;
const FALLBACK_ERROR_MESSAGE = "An unexpected error occurred";

export abstract class BaseServiceClient {
  protected readonly baseUrl: string;

  constructor(baseUrl: string) {
    this.baseUrl = baseUrl;
  }

  protected async get<T>(path: string): Promise<T> {
    return this.send<T>("GET", path);
  }

  protected async post<T, B = unknown>(path: string, body?: B): Promise<T> {
    return this.send<T>("POST", path, body);
  }

  protected async put<T, B = unknown>(path: string, body?: B): Promise<T> {
    return this.send<T>("PUT", path, body);
  }

  protected async delete<T>(path: string): Promise<T> {
    return this.send<T>("DELETE", path);
  }

  /**
   * Sends one JSON request to tempest-api and returns the parsed response body. A missing or falsy body sends no request body at all.
   */
  private async send<T>(method: HttpMethod, path: string, body?: unknown): Promise<T> {
    const requestBody = body ? JSON.stringify(body) : undefined;

    const response = await fetch(`${this.baseUrl}${path}`, {
      method,
      headers: this.createHeaders(),
      body: requestBody,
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
      throw await this.toServiceClientError(response);
    }

    return this.readJsonBody<T>(response);
  }

  /**
   * tempest-api sends a JSON error body ({ status, error, message }). If the body is missing or not JSON, fall back to the HTTP status.
   */
  private async toServiceClientError(response: Response): Promise<ServiceClientError> {
    let errorData: ServiceError;

    try {
      errorData = await response.json();
    } catch {
      errorData = {
        status: response.status,
        error: response.statusText,
        message: FALLBACK_ERROR_MESSAGE,
      };
    }

    return new ServiceClientError(response.status, errorData.error, errorData.message);
  }

  /**
   * Returns the parsed JSON body, or `undefined` when the response has no JSON body (204, empty, or a non-JSON content type).
   */
  private async readJsonBody<T>(response: Response): Promise<T> {
    if (response.status === HTTP_NO_CONTENT) {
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
