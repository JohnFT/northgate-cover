import type { RequestHandler } from 'express';

import { CsrfService } from '../modules/authentication/csrf.service';
import { SessionCookie } from '../modules/authentication/session-cookie';
import { BffError } from '../shared/errors/bff-error';

/** For mutations: requires the server-issued CSRF token of the caller's session. */
export function requireCsrf(csrf: CsrfService, sessionCookie: SessionCookie): RequestHandler {
  return (req, _res, next) => {
    if (!csrf.isValid(req, sessionCookie.read(req))) {
      throw BffError.csrfRejected();
    }
    next();
  };
}
