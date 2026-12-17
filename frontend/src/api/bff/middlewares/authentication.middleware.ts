import type { RequestHandler } from 'express';

import { AuthService } from '../modules/authentication/auth.service';
import { SessionCookie } from '../modules/authentication/session-cookie';
import { BffError } from '../shared/errors/bff-error';

/**
 * Requires a signed-in session and puts it in res.locals.session, with an
 * access token fresh enough to call the backend. Otherwise 401 (and the stale
 * session cookie is cleared).
 */
export function authenticate(auth: AuthService, sessionCookie: SessionCookie): RequestHandler {
  return async (req, res, next) => {
    const sessionId = sessionCookie.read(req);
    const session = sessionId ? await auth.getActiveSession(sessionId, res.locals['correlationId'] as string) : null;
    if (!session) {
      if (sessionId) {
        sessionCookie.clear(res);
      }
      throw BffError.unauthorized();
    }
    res.locals['session'] = session;
    next();
  };
}
