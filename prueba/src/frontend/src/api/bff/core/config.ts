import { randomBytes } from 'node:crypto';

import { LOCALES, type Locale } from '@shared/contracts/content.contract';
import { BACKEND_NAMES, type BackendName } from '@shared/contracts/session.contract';

/** Everything the BFF reads from the environment, loaded once at startup. */
export interface BffConfig {
  readonly server: {
    /** Origins the site is served from (BFF_PUBLIC_ORIGINS): allowed Origin for mutations. */
    readonly publicOrigins: readonly string[];
    /** Hosts SSR renders for (SSRF protection), derived from publicOrigins. */
    readonly allowedHosts: readonly string[];
    /** Express "trust proxy" (BFF_TRUST_PROXY), for the client IP behind a proxy. */
    readonly trustProxy: boolean | string;
    /** Swagger UI at /api/docs (BFF_SWAGGER_ENABLED). Local development only. */
    readonly swaggerEnabled: boolean;
  };
  readonly security: {
    /** BFF_SESSION_SECRET (base64, 32+ bytes): signs CSRF tokens, encrypts sessions in Redis. */
    readonly secret: Buffer;
    /** BFF_COOKIE_SECURE: false only for plain-HTTP local development. */
    readonly cookieSecure: boolean;
    /** Refresh the backend access token when it expires within this margin. */
    readonly refreshMarginMs: number;
    readonly loginRateLimit: { readonly max: number; readonly windowMs: number };
    /**
     * BFF_SERVICE_KEY: shared secret for the backend endpoints only the BFF may
     * call (issuing temporary passwords). Unset: forgotten passwords are off.
     */
    readonly serviceKey?: string;
  };
  readonly content: {
    /** BFF_DEFAULT_LOCALE (es, en): language when the browser asks for none we serve. */
    readonly defaultLocale: Locale;
    /** BFF_CURRENCY: currency of new quotations; must match the backend market (EUR). */
    readonly currency: string;
  };
  readonly services: {
    /**
     * The Spring backends, on the private network: the main one
     * (BFF_BACKEND_URL) and the simple one (BFF_SIMPLE_BACKEND_URL, optional).
     * BFF_DEFAULT_BACKEND picks the one a sign-in uses when none is chosen.
     */
    readonly northgate: BackendsConfig;
    /** Redis (BFF_REDIS_URL) for sessions and the refresh lock. Unset: in memory, one instance only. */
    readonly redis: { readonly url?: string };
    /**
     * SMTP (BFF_SMTP_URL, e.g. smtp://127.0.0.1:1025 for Mailpit) and the
     * sender (BFF_MAIL_FROM). Unset: emails are printed (development only).
     */
    readonly mail: { readonly smtpUrl?: string; readonly from: string };
  };
}

export function loadBffConfig(): BffConfig {
  const publicOrigins = envList(
    'BFF_PUBLIC_ORIGINS',
    'http://localhost:4200,http://localhost:4000',
  );
  const trustProxy = env('BFF_TRUST_PROXY');
  return {
    server: {
      publicOrigins,
      allowedHosts: publicOrigins.map((origin) => new URL(origin).host),
      trustProxy:
        trustProxy === undefined || trustProxy === 'false'
          ? false
          : trustProxy === 'true'
            ? true
            : trustProxy,
      swaggerEnabled: envBoolean('BFF_SWAGGER_ENABLED', false),
    },
    security: {
      secret: loadSecret(),
      cookieSecure: envBoolean('BFF_COOKIE_SECURE', true),
      refreshMarginMs: 60_000,
      loginRateLimit: { max: 10, windowMs: 60_000 },
      serviceKey: env('BFF_SERVICE_KEY'),
    },
    content: {
      defaultLocale: envChoice('BFF_DEFAULT_LOCALE', LOCALES, 'es'),
      currency: envCurrency('BFF_CURRENCY', 'EUR'),
    },
    services: {
      northgate: backends(),
      redis: { url: env('BFF_REDIS_URL') },
      mail: {
        smtpUrl: requiredInProduction('BFF_SMTP_URL'),
        from: env('BFF_MAIL_FROM') ?? 'Northgate Cover <no-reply@northgate.local>',
      },
    },
  };
}

export interface BackendsConfig {
  readonly baseUrls: Readonly<Partial<Record<BackendName, string>>>;
  readonly defaultBackend: BackendName;
  readonly timeoutMs: number;
}

function backends(): BackendsConfig {
  const simple = env('BFF_SIMPLE_BACKEND_URL');
  const baseUrls: Partial<Record<BackendName, string>> = {
    current: (env('BFF_BACKEND_URL') ?? 'http://127.0.0.1:8080').replace(/\/$/, ''),
    ...(simple ? { simple: simple.replace(/\/$/, '') } : {}),
  };
  const defaultBackend = envChoice('BFF_DEFAULT_BACKEND', BACKEND_NAMES, 'current');
  if (!baseUrls[defaultBackend]) {
    throw new Error(`BFF_DEFAULT_BACKEND=${defaultBackend} needs its URL (BFF_SIMPLE_BACKEND_URL)`);
  }
  return { baseUrls, defaultBackend, timeoutMs: 10_000 };
}

/** An environment variable; empty counts as unset. */
function env(name: string): string | undefined {
  const value = process.env[name];
  return value === undefined || value === '' ? undefined : value;
}

/** Required when NODE_ENV=production; optional in development. */
function requiredInProduction(name: string): string | undefined {
  const value = env(name);
  if (value === undefined && process.env['NODE_ENV'] === 'production') {
    throw new Error(`${name} is required in production`);
  }
  return value;
}

function envBoolean(name: string, fallback: boolean): boolean {
  const value = env(name);
  return value === undefined ? fallback : value.toLowerCase() === 'true';
}

function envChoice<T extends string>(name: string, choices: readonly T[], fallback: T): T {
  const value = env(name);
  if (value === undefined) return fallback;
  if (!(choices as readonly string[]).includes(value)) {
    throw new Error(`${name} must be one of ${choices.join(', ')}`);
  }
  return value as T;
}

function envCurrency(name: string, fallback: string): string {
  const value = env(name) ?? fallback;
  if (!/^[A-Z]{3}$/.test(value)) {
    throw new Error(`${name} must be an ISO 4217 code such as EUR`);
  }
  return value;
}

function envList(name: string, fallback: string): string[] {
  return (env(name) ?? fallback)
    .split(',')
    .map((item) => item.trim().replace(/\/$/, ''))
    .filter((item) => item.length > 0);
}

function loadSecret(): Buffer {
  const raw = env('BFF_SESSION_SECRET');
  if (!raw) {
    if (process.env['NODE_ENV'] === 'production') {
      throw new Error('BFF_SESSION_SECRET is required in production');
    }
    console.warn(
      '[bff] BFF_SESSION_SECRET is not set: using an ephemeral secret (development only).',
    );
    return randomBytes(32);
  }
  const secret = Buffer.from(raw, 'base64');
  if (secret.length < 32) {
    throw new Error('BFF_SESSION_SECRET must be base64 of at least 32 bytes');
  }
  return secret;
}
