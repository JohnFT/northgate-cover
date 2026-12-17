import type { Request, Response } from 'express';

import { COOKIES } from '../../shared/constants/http.constants';
import { Session } from './auth.models';

/** The browser's only credential: an opaque, HttpOnly session id. */
export class SessionCookie {
  private readonly name: string;

  constructor(private readonly secure: boolean) {
    this.name = COOKIES.session(secure);
  }

  read(req: Request): string | null {
    const value: unknown = req.cookies?.[this.name];
    return typeof value === 'string' && value.length > 0 ? value : null;
  }

  write(res: Response, session: Session): void {
    res.cookie(this.name, session.id, {
      httpOnly: true,
      secure: this.secure,
      sameSite: 'lax',
      path: '/',
      maxAge: session.expiresAt - Date.now(),
    });
  }

  clear(res: Response): void {
    res.clearCookie(this.name, { httpOnly: true, secure: this.secure, sameSite: 'lax', path: '/' });
  }
}
