import type { RequestHandler, Router } from 'express';

import { SecurityConfig } from '../../config/security.config';
import { DistributedLock } from '../../infrastructure/cache/distributed-lock';
import { NorthgateClient } from '../../infrastructure/clients/northgate/northgate.client';
import { authenticate } from '../../middlewares/authentication.middleware';
import { requireCsrf } from '../../middlewares/csrf.middleware';
import { loginRateLimit } from '../../middlewares/rate-limit.middleware';
import { AuthController } from './auth.controller';
import { authRoutes } from './auth.routes';
import { AuthService } from './auth.service';
import { CsrfService } from './csrf.service';
import { SessionCookie } from './session-cookie';
import { SessionRepository } from './session.repository';

export interface AuthenticationModule {
  readonly router: Router;
  readonly authService: AuthService;
  readonly csrf: CsrfService;
  readonly sessionCookie: SessionCookie;
  /** For other modules' routes: requires a signed-in session (res.locals.session). */
  readonly authenticate: RequestHandler;
  /** For other modules' mutations. */
  readonly requireCsrf: RequestHandler;
}

export function createAuthenticationModule(deps: {
  readonly northgate: NorthgateClient;
  readonly sessions: SessionRepository;
  readonly locks: DistributedLock;
  readonly security: SecurityConfig;
  readonly publicOrigins: readonly string[];
}): AuthenticationModule {
  const authService = new AuthService(deps.northgate, deps.sessions, deps.locks, deps.security.refreshMarginMs);
  const sessionCookie = new SessionCookie(deps.security.cookieSecure);
  const csrf = new CsrfService(deps.security.secret, deps.security.cookieSecure, deps.publicOrigins);
  const controller = new AuthController(authService, csrf, sessionCookie);

  const guards = {
    authenticate: authenticate(authService, sessionCookie),
    requireCsrf: requireCsrf(csrf, sessionCookie),
    loginRateLimit: loginRateLimit(deps.security.loginRateLimit),
  };

  return {
    router: authRoutes(controller, guards),
    authService,
    csrf,
    sessionCookie,
    authenticate: guards.authenticate,
    requireCsrf: guards.requireCsrf,
  };
}
