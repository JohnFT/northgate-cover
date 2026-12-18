import { BACKEND_NAMES, type BackendName } from '@shared/contracts/session.contract';
import type { Caller } from '../shared/caller';
import type { BackendsConfig } from './config';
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
  /** Backend to call; the default one when omitted. */
  readonly backend?: BackendName;
}

/**
 * fetch with a timeout and the correlation id. Network errors and 5xx become
 * 503; other non-2xx responses become BffError carrying the service's body.
 */
export class HttpClient {
  private readonly timeoutMs: number;

  constructor(private readonly backends: BackendsConfig) {
    this.timeoutMs = backends.timeoutMs;
  }

  /** Backends with a URL, the default first. */
  get available(): readonly BackendName[] {
    const configured = BACKEND_NAMES.filter((name) => this.backends.baseUrls[name]);
    return [this.backends.defaultBackend, ...configured.filter((n) => n !== this.backends.defaultBackend)];
  }

  get defaultBackend(): BackendName {
    return this.backends.defaultBackend;
  }

  /**
   * Both backends serve the same contract under /api/v1 (the main one keeps
   * /api as an alias), so repositories keep writing /api/... paths.
   */
  private urlOf(backend: BackendName | undefined, path: string): string {
    const name = backend ?? this.backends.defaultBackend;
    const baseUrl = this.backends.baseUrls[name];
    if (!baseUrl) {
      throw BffError.backendUnavailable(`Backend ${name} is not configured`);
    }
    return baseUrl + path.replace(/^\/api\//, '/api/v1/');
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
      response = await fetch(this.urlOf(request.backend, request.path), {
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
      backend: caller.backend,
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
      backend: caller.backend,
    });
    return response.json() as Promise<T>;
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
