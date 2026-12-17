import { Router } from 'express';

import { rateLimitPerClient, validateBody } from '../core/middlewares';
import type { AuthController } from './controllers/auth.controller';
import type { AuthGuards } from './middlewares/auth.middlewares';
import { validateLoginRequest } from './validators/auth.validation';

/** Mounted at /api/auth, behind CSRF (all of /api). Public except /session. */
export function authRoutes(
  controller: AuthController,
  guards: AuthGuards,
  loginRateLimit: { readonly max: number; readonly windowMs: number },
): Router {
  return Router()
    .get('/csrf', controller.issueCsrf)
    .post(
      '/login',
      rateLimitPerClient(loginRateLimit),
      validateBody(validateLoginRequest),
      controller.login,
    )
    .post('/logout', controller.logout)
    .get('/session', guards.authenticate, controller.session);
}
