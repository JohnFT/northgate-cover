import { Router } from 'express';

import type { ContentController } from './controllers/content.controller';

/** Mounted at /api/content. Public: the login pages need their texts. */
export function contentRoutes(controller: ContentController): Router {
  return Router().get('/pages/:page', controller.page);
}
