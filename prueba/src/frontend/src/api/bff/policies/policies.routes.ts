import { Router } from 'express';

import { requirePermissions as can } from '../auth';
import { validateBody as body } from '../core/middlewares';
import type { PoliciesController } from './controllers/policies.controller';
import {
  simulateEndorseBody,
  simulateCancelBody,
  cancelPolicyBody,
  endorsePolicyBody,
  withdrawCancellationBody,
} from './validators/policies.validation';

/** Backend permissions. They shape the UI; the backend authorizes every call again. */
export const POLICY_PERMISSIONS = {
  read: 'POLICY_READ',
  endorse: 'POLICY_ENDORSE',
  cancel: 'POLICY_CANCEL',
  withdrawCancellation: 'POLICY_WITHDRAW_CANCELLATION',
} as const;

const P = POLICY_PERMISSIONS;

/**
 * Mounted at /api/policies, already behind CSRF (all of /api) and authenticate
 * (this module). Each endpoint adds only what is its own: permission and body.
 */
export function policiesRoutes(controller: PoliciesController): Router {
  return Router()
    .post(
      '/:id/cancel/simulation',
      can(P.cancel),
      body(simulateCancelBody),
      controller.simulateCancel,
    )
    .post(
      '/:id/endorsements/simulation',
      can(P.endorse),
      body(simulateEndorseBody),
      controller.simulateEndorse,
    )
    .get('/', can(P.read), controller.search)
    .get('/:id', can(P.read), controller.findById)
    .get('/:id/movements', can(P.read), controller.findMovements)
    .post('/:id/endorsements', can(P.endorse), body(endorsePolicyBody), controller.endorse)
    .post('/:id/cancel', can(P.cancel), body(cancelPolicyBody), controller.cancel)
    .post(
      '/:id/endorsements/:version/withdraw',
      can(P.endorse),
      body(withdrawCancellationBody),
      controller.withdrawEndorsement,
    )
    .post(
      '/:id/cancellation/withdraw',
      can(P.withdrawCancellation),
      body(withdrawCancellationBody),
      controller.withdrawCancellation,
    );
}
