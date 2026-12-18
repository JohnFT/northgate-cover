import type { Request } from 'express';

import type { Locale, PageContent, PageId } from '@shared/contracts/content.contract';
import { ContentController, type UserResolver } from './controllers/content.controller';
import { contentRoutes } from './content.routes';
import { contentOpenApi } from './docs/content.openapi';
import { ContentService, type ContentSettings } from './services/content.service';

export { ContentService, type ContentSettings } from './services/content.service';

/** Wires the content module: catalogs → service → controller → router. */
export function createContentModule({
  settings,
  userOf,
}: {
  settings: ContentSettings;
  userOf: UserResolver;
}) {
  const service = new ContentService(settings);
  const controller = new ContentController(service, userOf);

  return {
    router: contentRoutes(controller),
    openApi: contentOpenApi,
    /** For SSR: the language of a page load (cookie, then Accept-Language). */
    localeOf: (req: Request): Locale => controller.localeOf(req),
    /** For SSR: the same answer as GET /api/content/pages/:page, without HTTP. */
    pageContent: <P extends PageId>(page: P, locale: Locale, permissions: readonly string[]) =>
      service.pageContent(page, locale, permissions) as PageContent<P>,
  };
}
