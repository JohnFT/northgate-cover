import { randomUUID } from 'node:crypto';

import type { Request, Response } from 'express';

import type {
  ChangePasswordRequest,
  ForgotPasswordRequest,
  LoginRequest,
  SessionView,
} from '@shared/contracts/session.contract';

import type { AuthCookies } from '../middlewares/auth.cookies';
import { sessionOf } from '../middlewares/auth.middlewares';
import type { Session } from '../repositories/session.repository';
import type { AuthService } from '../services/auth.service';
import type { PasswordResetService } from '../services/password-reset.service';

/** HTTP in, HTTP out: cookies and status codes here, sessions in AuthService. */
export class AuthController {
  constructor(
    private readonly auth: AuthService,
    private readonly passwordReset: PasswordResetService,
    private readonly cookies: AuthCookies,
  ) {}

  readonly issueCsrf = (req: Request, res: Response) => {
    this.cookies.issueCsrf(req, res);
    res.status(204).end();
  };

  readonly login = async (req: Request, res: Response) => {
    const { username, password, backend } = req.body as LoginRequest;
    const correlationId = res.locals['correlationId'] as string;
    const session = await this.auth.login(username, password, correlationId, backend);

    // Every login gets a new session id; the previous one is ended.
    const previous = this.cookies.sessionId(req);
    if (previous) {
      await this.auth.logout(previous, correlationId);
    }
    this.cookies.startSession(res, session);
    res.json(toView(session));
  };

  readonly logout = async (req: Request, res: Response) => {
    const sessionId = this.cookies.sessionId(req);
    if (sessionId) {
      await this.auth.logout(sessionId, res.locals['correlationId'] as string);
    }
    this.cookies.endSession(res);
    res.status(204).end();
  };

  /** 204 and a signed-out browser: the backend ended every session of the user. */
  readonly changePassword = async (req: Request, res: Response) => {
    await this.auth.changePassword(
      sessionOf(res),
      req.body as ChangePasswordRequest,
      res.locals['correlationId'] as string,
    );
    this.cookies.endSession(res);
    res.status(204).end();
  };

  /**
   * Always 202, right away: neither the answer nor its timing tells whether
   * the account exists (the work continues in the background).
   */
  readonly forgotPassword = (req: Request, res: Response) => {
    const { login } = req.body as ForgotPasswordRequest;
    this.passwordReset.requestTemporaryPassword(login, res.locals['correlationId'] as string);
    res.status(202).end();
  };

  readonly session = (_req: Request, res: Response) => {
    res.json(toView(sessionOf(res)));
  };

  // For SSR page loads (src/api/ssr), not routes.

  /** Server-only session. Never serialize this object. Never fails the page: errors mean "signed out". */
  async sessionForRender(req: Request): Promise<Session | null> {
    const sessionId = this.cookies.sessionId(req);
    if (!sessionId) {
      return null;
    }
    try {
      const session = await this.auth.getActiveSession(sessionId, randomUUID());
      return session ?? null;
    } catch (error) {
      console.error('[bff] could not resolve the session for SSR', error);
      return null;
    }
  }

  /** Issues the CSRF cookie when missing or stale, so the page's first mutation passes. */
  ensureCsrfCookie(req: Request, res: Response): void {
    this.cookies.ensureCsrf(req, res);
  }
}

/** What the browser sees of a session: never tokens. */
function toView(session: Session): SessionView {
  return { user: session.user, sessionExpiresAt: new Date(session.expiresAt).toISOString() };
}
