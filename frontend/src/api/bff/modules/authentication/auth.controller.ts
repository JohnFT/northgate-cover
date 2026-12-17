import type { Request, Response } from 'express';

import { LoginRequest } from '../../shared/contracts/session.contract';
import { AuthMapper } from './auth.mapper';
import { Session } from './auth.models';
import { AuthService } from './auth.service';
import { CsrfService } from './csrf.service';
import { SessionCookie } from './session-cookie';

/** HTTP only: reads the request, calls AuthService, writes cookies and JSON. */
export class AuthController {
  constructor(
    private readonly auth: AuthService,
    private readonly csrf: CsrfService,
    private readonly sessionCookie: SessionCookie,
  ) {}

  /** GET /api/auth/csrf */
  csrfToken = (req: Request, res: Response): void => {
    this.csrf.issue(res, this.sessionCookie.read(req));
    res.status(204).end();
  };

  /** POST /api/auth/login (body validated by validation.middleware) */
  login = async (req: Request, res: Response): Promise<void> => {
    const { username, password } = req.body as LoginRequest;
    const correlationId = res.locals['correlationId'] as string;

    const session = await this.auth.login(username, password, correlationId);

    // Every login gets a new session id; the previous one is ended.
    const previous = this.sessionCookie.read(req);
    if (previous) {
      await this.auth.logout(previous, correlationId);
    }
    this.sessionCookie.write(res, session);
    this.csrf.issue(res, session.id);
    res.json(AuthMapper.toView(session));
  };

  /** POST /api/auth/logout */
  logout = async (req: Request, res: Response): Promise<void> => {
    const sessionId = this.sessionCookie.read(req);
    if (sessionId) {
      await this.auth.logout(sessionId, res.locals['correlationId'] as string);
    }
    this.sessionCookie.clear(res);
    this.csrf.issue(res, null);
    res.status(204).end();
  };

  /** GET /api/auth/session (behind authentication.middleware) */
  session = (_req: Request, res: Response): void => {
    res.json(AuthMapper.toView(res.locals['session'] as Session));
  };
}
