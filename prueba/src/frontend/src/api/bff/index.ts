import cookieParser from 'cookie-parser';
import express, { Router, type Request, type Response } from 'express';

import { createAuthModule } from './auth';
import { createContentModule } from './content';
import { loadBffConfig, type BffConfig } from './core/config';
import { swaggerRoutes } from './core/docs';
import { HttpClient } from './core/http-client';
import { consoleMailer, createSmtpMailer, type Mailer } from './core/mailer';
import {
  accessLog,
  apiVersion,
  correlationId,
  errorHandler,
  noStore,
  notFound,
} from './core/middlewares';
import { RedisConnection } from './core/redis';
import { createMarketsModule } from './markets';
import { createOperationsModule } from './operations';
import { createPoliciesModule } from './policies';
import { createQuotesModule } from './quotes';
import { createUsersModule, USER_PERMISSIONS } from './users';
import { randomUUID } from 'node:crypto';
import { workspace } from './workspace';
import type { SsrRequestContext } from '../../app/core/auth/ssr-request-context';
import type { Locale, PageId } from '@shared/contracts/content.contract';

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
export function createBff(config: BffConfig, overrides: { mailer?: Mailer } = {}): Bff {
  // Infrastructure
  const backend = new HttpClient(config.services.northgate);
  const redis = config.services.redis.url ? new RedisConnection(config.services.redis.url) : null;
  const { smtpUrl, from } = config.services.mail;
  const mailer =
    overrides.mailer ?? (smtpUrl ? createSmtpMailer({ smtpUrl, from }) : consoleMailer);

  // Modules
  const auth = createAuthModule({ config, backend, redis, mailer });
  const quotes = createQuotesModule({ backend });
  const policies = createPoliciesModule({ backend });
  const operations = createOperationsModule({ backend });
  const users = createUsersModule({ backend });
  const markets = createMarketsModule({ backend });
  const content = createContentModule({
    settings: config.content,
    userOf: async (req) => (await auth.controller.sessionForRender(req))?.user ?? null,
  });
  const { csrfProtection, authenticate } = auth.guards;

  // /api. Middleware scope: all of /api here; per module at its mount
  // (authenticate); per endpoint in each *.routes.ts (permissions, body).
  const router = Router()
    .use(
      correlationId,
      accessLog,
      apiVersion,
      noStore,
      cookieParser(),
      csrfProtection,
      express.json({ limit: '16kb' }),
    )
    .use('/auth', auth.router) // public endpoints; /session authenticates itself
    .use('/content', content.router) // public: the login pages need their texts
    .use('/quotes', authenticate, quotes.router)
    .use('/policies', authenticate, policies.router)
    .use('/operations', authenticate, operations.router)
    .use('/users', authenticate, users.router)
    .use('/markets', authenticate, markets.router);

  if (config.server.swaggerEnabled) {
    router.use(
      '/docs',
      swaggerRoutes(
        [
          auth.openApi,
          content.openApi,
          quotes.openApi,
          policies.openApi,
          operations.openApi,
          users.openApi,
          markets.openApi,
        ],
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
      const user = session?.user ?? null;
      const locale = content.localeOf(req);
      // The page asks for its own content while rendering (TanStack Query)
      const page = {
        locale,
        content: async <P extends PageId>(id: P, requested: Locale) =>
          content.pageContent(id, requested, user?.permissions ?? []),
      };
      if (!session) return { user: null, ...page };
      // The role catalog, asked for while rendering like the content
      const roles =
        !user?.passwordChangeRequired && user?.permissions.includes(USER_PERMISSIONS.assignRoles)
          ? {
              roles: () =>
                users.service.roles({
                  accessToken: session.accessToken,
                  correlationId: randomUUID(),
                }),
            }
          : {};
      return {
        ...(await workspace(req, session, quotes.service, policies.service)),
        ...page,
        ...roles,
      };
    },
    ensureCsrfCookie: (req, res) => auth.controller.ensureCsrfCookie(req, res),
    close: async () => {
      await redis?.close();
    },
  };
}
