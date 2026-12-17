import { randomBytes } from 'node:crypto';

import { envBoolean, envOptional, isProduction } from './env';

export interface SecurityConfig {
  /** BFF_SESSION_SECRET (base64, 32+ bytes): signs CSRF tokens. */
  readonly secret: Buffer;
  /** BFF_COOKIE_SECURE: false only for plain-HTTP local development. */
  readonly cookieSecure: boolean;
  /** Refresh the backend access token when it expires within this margin. */
  readonly refreshMarginMs: number;
  readonly loginRateLimit: { readonly max: number; readonly windowMs: number };
}

export function loadSecurityConfig(): SecurityConfig {
  return {
    secret: loadSecret(),
    cookieSecure: envBoolean('BFF_COOKIE_SECURE', true),
    refreshMarginMs: 60_000,
    loginRateLimit: { max: 10, windowMs: 60_000 },
  };
}

function loadSecret(): Buffer {
  const raw = envOptional('BFF_SESSION_SECRET');
  if (!raw) {
    if (isProduction()) {
      throw new Error('BFF_SESSION_SECRET is required in production');
    }
    console.warn('[bff] BFF_SESSION_SECRET is not set: using an ephemeral secret (development only).');
    return randomBytes(32);
  }
  const secret = Buffer.from(raw, 'base64');
  if (secret.length < 32) {
    throw new Error('BFF_SESSION_SECRET must be base64 of at least 32 bytes');
  }
  return secret;
}
