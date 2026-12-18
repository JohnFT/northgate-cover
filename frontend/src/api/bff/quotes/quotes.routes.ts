import { Router } from 'express';

import { requirePermissions as can } from '../auth';
import { validateBody as body } from '../core/middlewares';
import type { QuotesController } from './controllers/quotes.controller';
import { simulationBody, createQuoteBody, quoteDecisionBody } from './validators/quotes.validation';

/** Backend permissions. They shape the UI; the backend authorizes every call again. */
export const QUOTE_PERMISSIONS = {
  read: 'QUOTE_READ',
  create: 'QUOTE_CREATE',
  approve: 'QUOTE_APPROVE',
  reject: 'QUOTE_REJECT',
  issuePolicy: 'POLICY_ISSUE',
} as const;

const P = QUOTE_PERMISSIONS;
const decision = body(quoteDecisionBody);

/**
 * Mounted at /api/quotes, already behind CSRF (all of /api) and authenticate
 * (this module). Each endpoint adds only what is its own: permission and body.
 */
export function quotesRoutes(controller: QuotesController): Router {
  return Router()
    .get('/markets', can(P.create), controller.markets)
    .post('/simulations', can(P.create), body(simulationBody), controller.simulate)
    .get('/', can(P.read), controller.search)
    .get('/:id', can(P.read), controller.findById)
    .post('/', can(P.create), body(createQuoteBody), controller.create)
    .post('/:id/approve', can(P.approve), decision, controller.approve)
    .post('/:id/reject', can(P.reject), decision, controller.reject)
    .post('/:id/issue', can(P.issuePolicy), decision, controller.issuePolicy);
}
