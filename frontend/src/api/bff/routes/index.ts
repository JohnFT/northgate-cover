import { Router, type RequestHandler } from 'express';

import { swaggerRoutes } from '../docs/swagger.routes';
import type { AuthenticationModule } from '../modules/authentication/auth.module';

export interface BffModules {
  readonly authentication: AuthenticationModule;
}

export interface DocsOptions {
  readonly enabled: boolean;
  readonly ensureCsrfCookie: RequestHandler;
}

/**
 * Every BFF route, relative to /api. New modules (quotations, policies...)
 * are mounted here.
 */
export function apiRoutes(modules: BffModules, docs: DocsOptions): Router {
  const router = Router().use('/auth', modules.authentication.router);
  if (docs.enabled) {
    router.use('/docs', swaggerRoutes(docs.ensureCsrfCookie));
  }
  return router;
}
