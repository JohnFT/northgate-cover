import { Router, type RequestHandler } from 'express';

import { validateBody } from '../../middlewares/validation.middleware';
import { AuthController } from './auth.controller';
import { validateLoginRequest } from './auth.validation';

export interface AuthRouteGuards {
  readonly authenticate: RequestHandler;
  readonly requireCsrf: RequestHandler;
  readonly loginRateLimit: RequestHandler;
}

/** Mounted at /api/auth. */
export function authRoutes(controller: AuthController, guards: AuthRouteGuards): Router {
  return Router()
    .get('/csrf', controller.csrfToken)
    .post('/login', guards.loginRateLimit, guards.requireCsrf, validateBody(validateLoginRequest), controller.login)
    .post('/logout', guards.requireCsrf, controller.logout)
    .get('/session', guards.authenticate, controller.session);
}
