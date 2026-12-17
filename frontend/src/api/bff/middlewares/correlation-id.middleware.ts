import { randomUUID } from 'node:crypto';

import type { RequestHandler } from 'express';

import { HEADERS } from '../shared/constants/http.constants';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/** Accepts the caller's X-Correlation-ID (UUID) or generates one; echoes it back. */
export const correlationId: RequestHandler = (req, res, next) => {
  const header = req.get(HEADERS.correlationId);
  const id = header && UUID.test(header) ? header.toLowerCase() : randomUUID();
  res.locals['correlationId'] = id;
  res.set(HEADERS.correlationId, id);
  next();
};
