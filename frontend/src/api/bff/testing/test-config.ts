import type { BffConfig } from '../app';
import { ORIGIN } from './browser';

/** BFF configuration for tests: plain HTTP, fixed secret, Swagger on, in-memory sessions. */
export function testConfig(
  backendUrl: string,
  overrides: {
    server?: Partial<BffConfig['server']>;
    security?: Partial<BffConfig['security']>;
    redisUrl?: string;
  } = {},
): BffConfig {
  return {
    server: {
      publicOrigins: [ORIGIN],
      allowedHosts: ['localhost:4200'],
      trustProxy: false,
      swaggerEnabled: true,
      ...overrides.server,
    },
    security: {
      secret: Buffer.alloc(32, 7),
      cookieSecure: false,
      refreshMarginMs: 60_000,
      loginRateLimit: { max: 10, windowMs: 60_000 },
      ...overrides.security,
    },
    services: {
      northgate: { baseUrl: backendUrl, timeoutMs: 2_000 },
      redis: { url: overrides.redisUrl },
    },
  };
}
