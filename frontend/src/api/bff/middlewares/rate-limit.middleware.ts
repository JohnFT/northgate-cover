import type { RequestHandler } from 'express';
import { rateLimit } from 'express-rate-limit';

import { BffError } from '../shared/errors/bff-error';

/**
 * Login attempts per client IP, per instance. It slows password guessing at
 * the edge; the backend's credential lock (5 attempts) stays authoritative.
 */
export function loginRateLimit(options: { readonly max: number; readonly windowMs: number }): RequestHandler {
  return rateLimit({
    windowMs: options.windowMs,
    limit: options.max,
    standardHeaders: 'draft-8',
    legacyHeaders: false,
    handler: (_req, _res, next) => next(BffError.tooManyRequests()),
  });
}
