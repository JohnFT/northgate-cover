import type { RequestHandler } from 'express';

import { BffError } from '../shared/errors/bff-error';

/** Unknown /api route: 404, never the SSR fallback. */
export const notFound: RequestHandler = () => {
  throw BffError.notFound();
};
