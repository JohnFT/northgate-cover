import { z } from 'zod';

import { LOCALES, PAGE_IDS, type PageId } from '@shared/contracts/content.contract';

export const pageIdParam = z.enum(PAGE_IDS as [PageId, ...PageId[]]);

/** Optional: an unknown value falls back to the cookie and the browser's languages. */
export const contentQuery = z.object({
  locale: z.enum(LOCALES).optional().catch(undefined),
});
