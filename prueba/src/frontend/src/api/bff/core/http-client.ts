import { API_VERSION, type ApiVersion } from '@shared/contracts/common.contract';
import type { Caller } from '../shared/caller';
import { HEADERS } from '../shared/constants';
import { BffError } from '../shared/errors';

export interface HttpRequest {
  readonly path: string;
  readonly correlationId: string;
  readonly method?: string;
  readonly headers?: Record<string, string>;
  readonly body?: unknown;
  /** Overrides the service timeout, for calls known to be slow. */
  readonly timeoutMs?: number;
  /** Version of the backend API (/api/{version}/...); v1 when omitted. */
  readonly apiVersion?: ApiVersion;
}

/**
 * fetch with a timeout and the correlation id. Network errors and 5xx become
 * 503; other non-2xx responses become BffError carrying the service's body.
 */
export class HttpClient {
  private readonly baseUrl: string;
  private readonly timeoutMs: number;

  constructor(service: { readonly baseUrl: string; readonly timeoutMs: number }) {
    this.baseUrl = service.baseUrl;
    this.timeoutMs = service.timeoutMs;
  }

  async send(request: HttpRequest): Promise<Response> {
    const headers: Record<string, string> = {
      ...request.headers,
      [HEADERS.correlationId]: request.correlationId,
    };
    if (request.body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }

    let response: Response;
    try {
      response = await fetch(this.baseUrl + versioned(request.path, request.apiVersion), {
        method: request.method ?? 'GET',
        headers,
        body: request.body === undefined ? undefined : JSON.stringify(request.body),
        redirect: 'manual',
        signal: AbortSignal.timeout(request.timeoutMs ?? this.timeoutMs),
      });
    } catch (error) {
      throw BffError.backendUnavailable(error);
    }

    if (response.status >= 500) {
      throw BffError.backendUnavailable(`${request.path} answered ${response.status}`);
    }
    if (!response.ok) {
      throw BffError.backendRejected(response.status, await response.json().catch(() => null));
    }
    return response;
  }

  /** GET as the caller (Bearer token); the JSON body. */
  async get<T>(caller: Caller, path: string): Promise<T> {
    const response = await this.send({
      path,
      correlationId: caller.correlationId,
      headers: { Authorization: `Bearer ${caller.accessToken}` },
      apiVersion: caller.apiVersion,
    });
    return response.json() as Promise<T>;
  }

  /**
   * POST as the caller (Bearer token); the JSON body. Commands pass the
   * browser's Idempotency-Key, so the backend replays a retry instead of
   * running it twice.
   */
  async post<T>(
    caller: Caller,
    path: string,
    body: unknown,
    options: { readonly idempotencyKey?: string; readonly timeoutMs?: number } = {},
  ): Promise<T> {
    const headers: Record<string, string> = { Authorization: `Bearer ${caller.accessToken}` };
    if (options.idempotencyKey !== undefined) {
      headers[HEADERS.idempotencyKey] = options.idempotencyKey;
    }
    const response = await this.send({
      path,
      correlationId: caller.correlationId,
      method: 'POST',
      body,
      headers,
      timeoutMs: options.timeoutMs,
      apiVersion: caller.apiVersion,
    });
    return response.json() as Promise<T>;
  }

  /** DELETE as the caller (Bearer token); no body expected (204). */
  async delete(caller: Caller, path: string): Promise<void> {
    await this.send({
      path,
      correlationId: caller.correlationId,
      method: 'DELETE',
      headers: { Authorization: `Bearer ${caller.accessToken}` },
      apiVersion: caller.apiVersion,
    });
  }
}

/** path?name=value&... with the defined values only; the path alone when there are none. */
export function withQuery(path: string, query: object): string {
  const params = new URLSearchParams(
    Object.entries(query)
      .filter(([, value]) => value !== undefined)
      .map(([name, value]) => [name, String(value)]),
  );
  return params.size > 0 ? `${path}?${params}` : path;
}

/** Value of a cookie the service set; a missing cookie is a contract breach (503). */
export function setCookieValue(response: Response, name: string): string {
  for (const header of response.headers.getSetCookie()) {
    const [pair] = header.split(';');
    const separator = pair.indexOf('=');
    const value = pair.slice(separator + 1).trim();
    if (separator > 0 && pair.slice(0, separator).trim() === name && value) {
      return value;
    }
  }
  throw BffError.backendUnavailable(`The service did not set the ${name} cookie`);
}

/** Repositories write /api/...; the backend serves /api/{version}/... */
function versioned(path: string, version: ApiVersion = API_VERSION): string {
  return path.replace(/^\/api\//, `/api/${version}/`);
}
