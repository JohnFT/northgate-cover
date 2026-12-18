import { Router } from 'express';

import { requirePermissions as can } from '../auth';
import { validateBody as body } from '../core/middlewares';
import type { MarketsController } from './controllers/markets.controller';
import {
  createMarketVersionBody,
  endMarketPeriodBody,
  scheduleMarketPeriodBody,
} from './validators/markets.validation';

/** Backend permission (administrators only). The backend authorizes every call again. */
export const MARKETS_PERMISSIONS = { manage: 'MARKET_MANAGE' } as const;

/**
 * Mounted at /api/markets, already behind CSRF (all of /api) and authenticate
 * (this module). The permission is the same for every endpoint, so it goes at
 * the router; each endpoint adds only its body.
 */
export function marketsRoutes(controller: MarketsController): Router {
  return Router()
    .use(can(MARKETS_PERMISSIONS.manage))
    .get('/', controller.overview)
    .post('/versions', body(createMarketVersionBody), controller.createVersion)
    .post('/periods', body(scheduleMarketPeriodBody), controller.schedule)
    .post('/periods/:id/end', body(endMarketPeriodBody), controller.end)
    .delete('/periods/:id', controller.cancel);
}
