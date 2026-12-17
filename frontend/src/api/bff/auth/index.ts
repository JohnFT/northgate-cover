import type { BffConfig } from '../core/config';
import type { HttpClient } from '../core/http-client';
import type { Mailer } from '../core/mailer';
import { createLock, type RedisConnection } from '../core/redis';
import { AuthCookies } from './middlewares/auth.cookies';
import { authOpenApi } from './docs/auth.openapi';
import { authRoutes } from './auth.routes';
import { AuthController } from './controllers/auth.controller';
import { authGuards } from './middlewares/auth.middlewares';
import { AuthRepository } from './repositories/auth.repository';
import { createSessionRepository } from './repositories/session.repository';
import { AuthService, REFRESH_LOCK } from './services/auth.service';
import { PasswordResetService } from './services/password-reset.service';

export { callerOf, requirePermissions, type AuthGuards } from './middlewares/auth.middlewares';

type Deps = {
  config: BffConfig;
  backend: HttpClient;
  redis: RedisConnection | null;
  mailer: Mailer;
};

/** Wires the auth module. No logic here: each decision lives in its layer. */
export function createAuthModule({ config, backend, redis, mailer }: Deps) {
  const { security, server } = config;

  const repository = new AuthRepository(backend, security.serviceKey);
  const sessions = createSessionRepository(redis, security.secret);
  const lock = createLock(redis, REFRESH_LOCK);
  const service = new AuthService(repository, sessions, lock, security.refreshMarginMs);

  const cookies = new AuthCookies({
    secret: security.secret,
    secure: security.cookieSecure,
    allowedOrigins: server.publicOrigins,
  });
  const guards = authGuards(service, cookies);
  const passwordReset = new PasswordResetService(repository, mailer, server.publicOrigins[0]);
  const controller = new AuthController(service, passwordReset, cookies);

  return {
    router: authRoutes(controller, guards, security.loginRateLimit),
    guards, // csrfProtection for all of /api, authenticate per private module
    controller, // for SSR: currentUser(), ensureCsrfCookie()
    openApi: authOpenApi,
  };
}
