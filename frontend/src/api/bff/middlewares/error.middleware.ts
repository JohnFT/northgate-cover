import type { ErrorRequestHandler } from 'express';

import { BffError } from '../shared/errors/bff-error';

/** The only place errors become HTTP responses: RFC 9457 Problem Details. */
export const errorHandler: ErrorRequestHandler = (error, _req, res, next) => {
  if (res.headersSent) {
    next(error);
    return;
  }
  const correlationId = res.locals['correlationId'] as string | undefined;
  const failure = toBffError(error);

  if (failure.status >= 500) {
    console.error(`[bff] ${failure.message} (correlationId=${correlationId})`, failure.cause ?? error);
  }
  res.status(failure.status).type('application/problem+json');

  // Backend 4xx Problem Details pass through unchanged.
  if (failure.backendProblem && typeof failure.backendProblem === 'object') {
    res.json(failure.backendProblem);
    return;
  }
  res.json({
    type: `urn:northgate:bff:error:${failure.code.toLowerCase().replaceAll('_', '-')}`,
    title: failure.message,
    status: failure.status,
    code: failure.code,
    correlationId,
    timestamp: new Date().toISOString(),
  });
};

function toBffError(error: unknown): BffError {
  if (error instanceof BffError) {
    return error;
  }
  // express.json() rejects malformed bodies with a 4xx status.
  const status = (error as { status?: number } | null)?.status;
  if (typeof status === 'number' && status >= 400 && status < 500) {
    return new BffError(400, 'INVALID_REQUEST', 'Malformed request');
  }
  return new BffError(500, 'INTERNAL_ERROR', 'Unexpected error', undefined, error);
}
