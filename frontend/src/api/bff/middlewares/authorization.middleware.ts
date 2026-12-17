import type { RequestHandler } from 'express';

import type { Session } from '../modules/authentication/auth.models';
import { BffError } from '../shared/errors/bff-error';

/**
 * Requires every listed permission (after authenticate). It saves a backend
 * round trip and shapes pages; the backend still authorizes every call.
 */
export function requirePermissions(...permissions: string[]): RequestHandler {
  return (_req, res, next) => {
    const session = res.locals['session'] as Session | undefined;
    if (!session) {
      throw BffError.unauthorized();
    }
    if (!permissions.every((permission) => session.user.permissions.includes(permission))) {
      throw BffError.forbidden();
    }
    next();
  };
}
