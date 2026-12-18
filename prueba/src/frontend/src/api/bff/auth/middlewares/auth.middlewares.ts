import type { ApiVersion } from '@shared/contracts/common.contract';
import type { RequestHandler, Response } from 'express';

import type { AuthCookies } from './auth.cookies';
import type { Caller } from '../../shared/caller';
import { BffError } from '../../shared/errors';
import type { Session } from '../repositories/session.repository';
import type { AuthService } from '../services/auth.service';

/** Methods that never change state: CSRF does not apply. */
const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS']);

/**
 * Session guards, mounted once and never per endpoint (bff/index.ts):
 * csrfProtection on all of /api, authenticate on each private module.
 */
export interface AuthGuards {
  /** Every mutation (POST, PUT, PATCH, DELETE): the CSRF token of the caller's session; otherwise 403. */
  readonly csrfProtection: RequestHandler;
  /** Signed-in session in res.locals.session, with a fresh access token; otherwise 401. */
  readonly authenticate: RequestHandler;
}

export function authGuards(auth: AuthService, cookies: AuthCookies): AuthGuards {
  return {
    authenticate: async (req, res, next) => {
      const sessionId = cookies.sessionId(req);
      const session = sessionId
        ? await auth.getActiveSession(sessionId, res.locals['correlationId'] as string)
        : null;
      if (!session) {
        if (sessionId) {
          cookies.clearSession(res); // stale cookie
        }
        throw BffError.unauthorized();
      }
      res.locals['session'] = session;
      next();
    },

    csrfProtection: (req, _res, next) => {
      if (!SAFE_METHODS.has(req.method) && !cookies.isCsrfValid(req)) {
        throw BffError.csrfRejected();
      }
      next();
    },
  };
}

/**
 * Per endpoint, after authenticate: every listed permission; otherwise 403.
 * It saves a backend round trip; the backend still authorizes every call.
 */
export function requirePermissions(...permissions: string[]): RequestHandler {
  return (_req, res, next) => {
    const session = sessionOf(res);
    if (!permissions.every((permission) => session.user.permissions.includes(permission))) {
      throw BffError.forbidden();
    }
    next();
  };
}

/** After authenticate: the session it stored. */
export function sessionOf(res: Response): Session {
  const session = res.locals['session'] as Session | undefined;
  if (!session) {
    throw BffError.unauthorized();
  }
  return session;
}

/** After authenticate: the caller for backend calls (access token + correlation id). */
export function callerOf(res: Response): Caller {
  return {
    accessToken: sessionOf(res).accessToken,
    correlationId: res.locals['correlationId'] as string,
    apiVersion: res.locals['apiVersion'] as ApiVersion,
  };
}
