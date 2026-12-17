import { createHmac, randomBytes, timingSafeEqual } from 'node:crypto';

import type { Request, Response } from 'express';

import { COOKIES, HEADERS } from '../../shared/constants';
import type { Session } from '../repositories/session.repository';

/**
 * The auth module's cookies, the only HTTP state of a browser:
 *
 * - the session cookie: an opaque, HttpOnly session id (the browser's only credential);
 * - the CSRF cookie (signed double submit): token = nonce.HMAC(nonce + session id).
 *   Angular copies this readable cookie into the X-XSRF-TOKEN header on every
 *   mutation; the signature ties the token to the current session, so a cookie
 *   planted by another site fails.
 */
export class AuthCookies {
  private readonly sessionName: string;

  constructor(
    private readonly options: {
      readonly secret: Buffer;
      readonly secure: boolean;
      readonly allowedOrigins: readonly string[];
    },
  ) {
    this.sessionName = COOKIES.session(options.secure);
  }

  // Session cookie

  sessionId(req: Request): string | null {
    const value: unknown = req.cookies?.[this.sessionName];
    return typeof value === 'string' && value.length > 0 ? value : null;
  }

  /** After login: the new session id, and a CSRF token signed for it. */
  startSession(res: Response, session: Session): void {
    res.cookie(this.sessionName, session.id, {
      httpOnly: true,
      secure: this.options.secure,
      sameSite: 'lax',
      path: '/',
      maxAge: session.expiresAt - Date.now(),
    });
    this.issueCsrfFor(res, session.id);
  }

  /** After logout: no session, and a CSRF token for the signed-out browser. */
  endSession(res: Response): void {
    this.clearSession(res);
    this.issueCsrfFor(res, null);
  }

  /** The cookie points to a session that no longer exists. */
  clearSession(res: Response): void {
    res.clearCookie(this.sessionName, {
      httpOnly: true,
      secure: this.options.secure,
      sameSite: 'lax',
      path: '/',
    });
  }

  // CSRF cookie

  /** A fresh token for the browser's current session (GET /api/auth/csrf). */
  issueCsrf(req: Request, res: Response): void {
    this.issueCsrfFor(res, this.sessionId(req));
  }

  /**
   * For page loads: the browser always holds a token for its current session.
   * Without the cookie, Angular sends no header and every mutation gets 403.
   */
  ensureCsrf(req: Request, res: Response): void {
    if (!this.isSignedFor(req.cookies?.[COOKIES.csrf], this.sessionId(req))) {
      this.issueCsrf(req, res);
    }
  }

  /** Mutations: allowed origin, header equal to the cookie, cookie signed for this session. */
  isCsrfValid(req: Request): boolean {
    const cookie: unknown = req.cookies?.[COOKIES.csrf];
    return (
      this.isAllowedOrigin(req) &&
      cookie === req.get(HEADERS.csrf) &&
      this.isSignedFor(cookie, this.sessionId(req))
    );
  }

  private issueCsrfFor(res: Response, sessionId: string | null): void {
    const nonce = randomBytes(16).toString('base64url');
    res.cookie(COOKIES.csrf, `${nonce}.${this.sign(nonce, sessionId)}`, {
      httpOnly: false,
      secure: this.options.secure,
      sameSite: 'strict',
      path: '/',
    });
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
    return !!origin && this.options.allowedOrigins.includes(origin);
  }

  private sign(nonce: string, sessionId: string | null): string {
    return createHmac('sha256', this.options.secret)
      .update(`${nonce}|${sessionId ?? ''}`)
      .digest('base64url');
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
