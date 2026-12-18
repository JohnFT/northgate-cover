import cookieParser from 'cookie-parser';
import express, { Router, type Request, type Response } from 'express';

import { createAuthModule } from './auth';
import { loadBffConfig, type BffConfig } from './core/config';
import { swaggerRoutes } from './core/docs';
import { HttpClient } from './core/http-client';
import { correlationId, errorHandler, noStore, notFound } from './core/middlewares';
import { RedisConnection } from './core/redis';
import { createOperationsModule } from './operations';
import { createPoliciesModule } from './policies';
import { createQuotesModule } from './quotes';
import { randomUUID } from 'node:crypto';
import type { SsrRequestContext } from '../../app/core/auth/ssr-request-context';

export { loadBffConfig, type BffConfig };

export interface Bff {
  /** The /api router (src/api/index.ts mounts it). */
  readonly router: Router;
  /** For SSR page loads: the signed-in user, or null. Needs parsed cookies. */
  pageContext(req: Request): Promise<SsrRequestContext>;
  /** For SSR page loads: issues the CSRF cookie when missing or stale. */
  ensureCsrfCookie(req: Request, res: Response): void;
  /** Closes connections (Redis) on shutdown. */
  close(): Promise<void>;
}

/**
 * The BFF (ADR 0005). Shared infrastructure first, then each module (its
 * index.ts is its composition root), then the /api router.
 */
export function createBff(config: BffConfig): Bff {
  // Infrastructure
  const backend = new HttpClient(config.services.northgate);
  const redis = config.services.redis.url ? new RedisConnection(config.services.redis.url) : null;

  // Modules
  const auth = createAuthModule({ config, backend, redis });
  const quotes = createQuotesModule({ backend });
  const policies = createPoliciesModule({ backend });
  const operations = createOperationsModule({ backend });
  const { csrfProtection, authenticate } = auth.guards;

  // /api. Middleware scope: all of /api here; per module at its mount
  // (authenticate); per endpoint in each *.routes.ts (permissions, body).
  const router = Router()
    .use(correlationId, noStore, cookieParser(), csrfProtection, express.json({ limit: '16kb' }))
    .use('/auth', auth.router) // public endpoints; /session authenticates itself
    .use('/quotes', authenticate, quotes.router)
    .use('/policies', authenticate, policies.router)
    .use('/operations', authenticate, operations.router);

  if (config.server.swaggerEnabled) {
    router.use(
      '/docs',
      swaggerRoutes(
        [auth.openApi, quotes.openApi, policies.openApi, operations.openApi],
        (req, res, next) => {
          auth.controller.ensureCsrfCookie(req, res);
          next();
        },
      ),
    );
  }

  router.use(notFound).use(errorHandler);

  return {
    router,
    async pageContext(req) {
      const session = await auth.controller.sessionForRender(req);
      if (!session) return { user: null };
      const { user } = session;
      const path = req.path.replace(/\/$/, '');
      const review = path === '/risk-review';
      if ((!review && path !== '/quotes') || !user.permissions.includes('QUOTE_READ'))
        return { user };
      try {
        const page = await quotes.service.search(
          { accessToken: session.accessToken, correlationId: randomUUID() },
          review ? { reviewStatus: 'PENDING', status: 'OPEN', size: 10 } : { size: 10 },
        );
        return { user, quotes: page };
      } catch {
        // Keep the workspace available with a retry action when the read model is unavailable.
        return { user, quotes: null };
      }
    },
    ensureCsrfCookie: (req, res) => auth.controller.ensureCsrfCookie(req, res),
    close: async () => {
      await redis?.close();
    },
  };
}
