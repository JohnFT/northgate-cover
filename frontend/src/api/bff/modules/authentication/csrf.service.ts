import { createHmac, randomBytes, timingSafeEqual } from 'node:crypto';

import type { Request, Response } from 'express';

import { COOKIES, HEADERS } from '../../shared/constants/http.constants';

/**
 * Server-issued CSRF tokens (signed double submit). Token =
 * nonce.HMAC(nonce + session id). Angular copies the readable cookie into
 * the X-XSRF-TOKEN header on every mutation; the signature ties the token to
 * the current session, so a cookie planted by another site fails.
 */
export class CsrfService {
  constructor(
    private readonly secret: Buffer,
    private readonly secure: boolean,
    private readonly allowedOrigins: readonly string[],
  ) {}

  issue(res: Response, sessionId: string | null): void {
    const nonce = randomBytes(16).toString('base64url');
    res.cookie(COOKIES.csrf, `${nonce}.${this.sign(nonce, sessionId)}`, {
      httpOnly: false,
      secure: this.secure,
      sameSite: 'strict',
      path: '/',
    });
  }

  /**
   * For page loads: the browser always holds a token for its current session.
   * Without the cookie, Angular sends no header and every mutation gets 403.
   */
  ensureIssued(req: Request, res: Response, sessionId: string | null): void {
    if (!this.isSignedFor(req.cookies?.[COOKIES.csrf], sessionId)) {
      this.issue(res, sessionId);
    }
  }

  /** Mutations: allowed origin, header equal to the cookie, cookie signed for this session. */
  isValid(req: Request, sessionId: string | null): boolean {
    const cookie: unknown = req.cookies?.[COOKIES.csrf];
    return this.isAllowedOrigin(req) && cookie === req.get(HEADERS.csrf) && this.isSignedFor(cookie, sessionId);
  }

  private isSignedFor(token: unknown, sessionId: string | null): boolean {
    if (typeof token !== 'string') {
      return false;
    }
    const [nonce, signature] = token.split('.');
    return !!nonce && !!signature && equal(signature, this.sign(nonce, sessionId));
  }

  private isAllowedOrigin(req: Request): boolean {
    const origin = req.get('Origin') ?? originOf(req.get('Referer'));
    return !!origin && this.allowedOrigins.includes(origin);
  }

  private sign(nonce: string, sessionId: string | null): string {
    return createHmac('sha256', this.secret).update(`${nonce}|${sessionId ?? ''}`).digest('base64url');
  }
}

function equal(a: string, b: string): boolean {
  return a.length === b.length && timingSafeEqual(Buffer.from(a), Buffer.from(b));
}

function originOf(referer: string | undefined): string | null {
  try {
    return referer ? new URL(referer).origin : null;
  } catch {
    return null;
  }
}
