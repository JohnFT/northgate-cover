import { Router } from 'express';

import { requirePermissions as can } from '../auth';
import { validateBody as body } from '../core/middlewares';
import type { OperationsController } from './controllers/operations.controller';
import { operationReasonBody } from './validators/operations.validation';

/** Backend permissions (administrators only). The backend authorizes every call again. */
export const OPERATIONS_PERMISSIONS = {
  outboxRead: 'OUTBOX_READ',
  outboxReplay: 'OUTBOX_REPLAY',
  projections: 'PROJECTION_ADMINISTER',
} as const;

const P = OPERATIONS_PERMISSIONS;
const reason = body(operationReasonBody);

/**
 * Mounted at /api/operations, already behind CSRF (all of /api) and
 * authenticate (this module). Each endpoint adds only what is its own:
 * permission and body.
 */
export function operationsRoutes(controller: OperationsController): Router {
  return Router()
    .get('/outbox', can(P.outboxRead), controller.outboxStatus)
    .get('/outbox/failed', can(P.outboxRead), controller.failedMessages)
    .post('/outbox/:eventId/replay', can(P.outboxReplay), reason, controller.replay)
    .get('/projections/stalled', can(P.projections), controller.stalledAggregates)
    .get('/projections/checkpoints/:aggregateId', can(P.projections), controller.checkpoints)
    .post('/projections/rebuild', can(P.projections), reason, controller.rebuild);
}
