import { RenderMode, ServerRoute } from '@angular/ssr';

/**
 * Every page depends on the session, so pages are rendered per request and
 * never prerendered (ADR 0005 section 5).
 */
export const serverRoutes: ServerRoute[] = [
  {
    path: '**',
    renderMode: RenderMode.Server,
  },
];
