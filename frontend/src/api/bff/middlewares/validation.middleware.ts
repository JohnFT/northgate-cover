import type { RequestHandler } from 'express';

/**
 * Validates and normalizes the JSON body with a module's validator, which
 * throws BffError.validation() on invalid input.
 */
export function validateBody<T>(validator: (body: unknown) => T): RequestHandler {
  return (req, _res, next) => {
    req.body = validator(req.body);
    next();
  };
}
