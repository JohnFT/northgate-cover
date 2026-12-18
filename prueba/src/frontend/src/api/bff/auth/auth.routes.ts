import { Router } from 'express';

import { rateLimitPerClient, validateBody } from '../core/middlewares';
import type { AuthController } from './controllers/auth.controller';
import type { AuthGuards } from './middlewares/auth.middlewares';
import { changePasswordBody, forgotPasswordBody, loginBody } from './validators/auth.validation';

/**
 * Mounted at /api/auth, behind CSRF (all of /api). Public except /session and
 * /change-password. Password attempts and forgotten-password requests are
 * limited per client like logins (each with its own counter).
 */
export function authRoutes(
  controller: AuthController,
  guards: AuthGuards,
  loginRateLimit: { readonly max: number; readonly windowMs: number },
): Router {
  return Router()
    .get('/csrf', controller.issueCsrf)
    .post('/login', rateLimitPerClient(loginRateLimit), validateBody(loginBody), controller.login)
    .post('/logout', controller.logout)
    .get('/session', guards.authenticate, controller.session)
    .post(
      '/change-password',
      guards.authenticate,
      rateLimitPerClient(loginRateLimit),
      validateBody(changePasswordBody),
      controller.changePassword,
    )
    .post(
      '/forgot-password',
      rateLimitPerClient(loginRateLimit),
      validateBody(forgotPasswordBody),
      controller.forgotPassword,
    );
}
