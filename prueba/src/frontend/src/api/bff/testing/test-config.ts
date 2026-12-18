import type { BffConfig } from '..';
import { ORIGIN } from './browser';

/** The BFF's X-Service-Key in tests; the fake backend expects it. */
export const TEST_SERVICE_KEY = 'test-service-key-0123456789abcdefghij';

/** BFF configuration for tests: plain HTTP, fixed secret, Swagger on, in-memory sessions. */
export function testConfig(
  backendUrl: string,
  overrides: {
    server?: Partial<BffConfig['server']>;
    security?: Partial<BffConfig['security']>;
    redisUrl?: string;
    /** URL of a second (simple) backend; only the main one when omitted. */
    simpleBackendUrl?: string;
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
      serviceKey: TEST_SERVICE_KEY,
      ...overrides.security,
    },
    content: { defaultLocale: 'es', currency: 'EUR' },
    services: {
      northgate: {
        baseUrls: {
          current: backendUrl,
          ...(overrides.simpleBackendUrl ? { simple: overrides.simpleBackendUrl } : {}),
        },
        defaultBackend: 'current',
        timeoutMs: 2_000,
      },
      redis: { url: overrides.redisUrl },
      mail: { from: 'Northgate Cover <no-reply@northgate.test>' },
    },
  };
}
