import { AngularNodeAppEngine, writeResponseToNodeResponse } from '@angular/ssr/node';
import type { RequestHandler } from 'express';

import type { SsrRequestContext } from '../../app/core/auth/ssr-request-context';
import type { Bff } from '../bff/app';

/**
 * Renders the Angular application. The signed-in user (never a token) is
 * passed to the render through REQUEST_CONTEXT.
 */
export function ssrHandler(bff: Bff, allowedHosts: readonly string[]): RequestHandler {
  // SSRF protection: render only for the hosts the site is served from.
  const angularApp = new AngularNodeAppEngine({ allowedHosts });

  return async (req, res, next) => {
    bff.ensureCsrfCookie(req, res);
    const user = await bff.currentUser(req);
    if (user) {
      res.setHeader('Cache-Control', 'private, no-store');
    }
    const context: SsrRequestContext = { user };
    const response = await angularApp.handle(req, context);
    if (response) {
      await writeResponseToNodeResponse(response, res);
    } else {
      next();
    }
  };
}
