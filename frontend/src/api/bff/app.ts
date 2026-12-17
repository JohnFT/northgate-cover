import { randomUUID } from 'node:crypto';

import cookieParser from 'cookie-parser';
import express, { Router, type Request, type Response } from 'express';

import { loadSecurityConfig, SecurityConfig } from './config/security.config';
import { loadServerConfig, ServerConfig } from './config/server.config';
import { loadServicesConfig, ServicesConfig } from './config/services.config';
import { DistributedLock, InMemoryLock, RedisLock } from './infrastructure/cache/distributed-lock';
import { RedisConnection } from './infrastructure/cache/redis.client';
import { NorthgateClient } from './infrastructure/clients/northgate/northgate.client';
import { createHttpClient } from './infrastructure/http/http-client.factory';
import { correlationId } from './middlewares/correlation-id.middleware';
import { errorHandler } from './middlewares/error.middleware';
import { notFound } from './middlewares/not-found.middleware';
import { createAuthenticationModule } from './modules/authentication/auth.module';
import { RedisSessionRepository } from './modules/authentication/redis-session.repository';
import { InMemorySessionRepository, SessionRepository } from './modules/authentication/session.repository';
import { apiRoutes } from './routes';
import type { CurrentUser } from './shared/contracts/session.contract';
import { Encryption } from './shared/utils/encryption';

export interface BffConfig {
  readonly server: ServerConfig;
  readonly security: SecurityConfig;
  readonly services: ServicesConfig;
}

export function loadBffConfig(): BffConfig {
  return { server: loadServerConfig(), security: loadSecurityConfig(), services: loadServicesConfig() };
}

export interface Bff {
  /** The /api router (src/api/index.ts mounts it). */
  readonly router: Router;
  /** For SSR page loads: the signed-in user, or null. Needs parsed cookies. */
  currentUser(req: Request): Promise<CurrentUser | null>;
  /** For SSR page loads: issues the CSRF cookie when missing or stale. */
  ensureCsrfCookie(req: Request, res: Response): void;
  /** Closes connections (Redis) on shutdown. */
  close(): Promise<void>;
}

/** Composition root: infrastructure → modules → routes → middlewares. */
export function createBff(config: BffConfig): Bff {
  const northgate = new NorthgateClient(createHttpClient(config.services.northgate));
  const store = createSessionStore(config);

  const authentication = createAuthenticationModule({
    northgate,
    sessions: store.sessions,
    locks: store.locks,
    security: config.security,
    publicOrigins: config.server.publicOrigins,
  });

  const ensureCsrfCookie = (req: Request, res: Response) =>
    authentication.csrf.ensureIssued(req, res, authentication.sessionCookie.read(req));

  const router = Router()
    .use(correlationId)
    .use((_req, res, next) => {
      res.set('Cache-Control', 'no-store');
      next();
    })
    .use(cookieParser())
    .use(express.json({ limit: '16kb' }))
    .use(
      apiRoutes(
        { authentication },
        {
          enabled: config.server.swaggerEnabled,
          ensureCsrfCookie: (req, res, next) => {
            ensureCsrfCookie(req, res);
            next();
          },
        },
      ),
    )
    .use(notFound)
    .use(errorHandler);

  return {
    router,
    async currentUser(req) {
      const sessionId = authentication.sessionCookie.read(req);
      if (!sessionId) {
        return null;
      }
      try {
        const session = await authentication.authService.getActiveSession(sessionId, randomUUID());
        return session?.user ?? null;
      } catch (error) {
        console.error('[bff] could not resolve the session for SSR', error);
        return null;
      }
    },
    ensureCsrfCookie,
    close: store.close,
  };
}

/** Redis when BFF_REDIS_URL is set (several instances); otherwise memory (one local instance). */
function createSessionStore(config: BffConfig): {
  sessions: SessionRepository;
  locks: DistributedLock;
  close: () => Promise<void>;
} {
  const url = config.services.redis.url;
  if (!url) {
    return { sessions: new InMemorySessionRepository(), locks: new InMemoryLock(), close: async () => undefined };
  }
  const redis = new RedisConnection(url);
  return {
    sessions: new RedisSessionRepository(redis, new Encryption(config.security.secret)),
    // The lock outlives one refresh (csrf + refresh + me, 10 s timeout each).
    locks: new RedisLock(redis, { ttlMs: 35_000, waitMs: 35_000, pollMs: 50 }),
    close: () => redis.close(),
  };
}
