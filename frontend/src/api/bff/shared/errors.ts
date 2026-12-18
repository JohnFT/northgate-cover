/** One invalid field, as the backend reports it in Problem Details `errors[]`. */
export interface FieldError {
  readonly field: string;
  readonly code: string;
  readonly message: string;
}

/**
 * Every failure the BFF reports. Services and clients throw it; only
 * errorHandler (core/middlewares.ts) turns it into an HTTP response (Problem Details).
 */
export class BffError extends Error {
  constructor(
    readonly status: number,
    readonly code: string,
    message: string,
    /** Backend Problem Details, passed to the browser unchanged. */
    readonly backendProblem?: unknown,
    cause?: unknown,
    /** Field errors (VALIDATION_ERROR), sent as `errors[]`. */
    readonly errors: readonly FieldError[] = [],
  ) {
    super(message, { cause });
    this.name = 'BffError';
  }

  static unauthorized(): BffError {
    return new BffError(401, 'AUTHENTICATION_FAILED', 'Authentication required');
  }

  static forbidden(): BffError {
    return new BffError(403, 'ACCESS_DENIED', 'You do not have permission to access this resource');
  }

  static csrfRejected(): BffError {
    return new BffError(403, 'CSRF_REJECTED', 'Missing or invalid CSRF token or origin');
  }

  static validation(message: string, errors: readonly FieldError[] = []): BffError {
    return new BffError(400, 'VALIDATION_ERROR', message, undefined, undefined, errors);
  }

  static notFound(): BffError {
    return new BffError(404, 'NOT_FOUND', 'Not found');
  }

  static tooManyRequests(): BffError {
    return new BffError(429, 'TOO_MANY_REQUESTS', 'Too many attempts; try again later');
  }

  static backendRejected(status: number, problem: unknown): BffError {
    return new BffError(status, 'BACKEND_REJECTED', 'Rejected by the backend', problem);
  }

  static backendUnavailable(cause?: unknown): BffError {
    return new BffError(503, 'BACKEND_UNAVAILABLE', 'The backend is unavailable', undefined, cause);
  }

  static sessionStoreUnavailable(cause?: unknown): BffError {
    return new BffError(
      503,
      'SESSION_STORE_UNAVAILABLE',
      'The session store is unavailable',
      undefined,
      cause,
    );
  }
}
