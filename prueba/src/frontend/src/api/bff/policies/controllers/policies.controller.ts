import type { Request, Response } from 'express';

import { callerOf } from '../../auth';
import { HEADERS } from '../../shared/constants';
import type {
  CancelPolicyRequest,
  EndorsePolicyRequest,
  WithdrawCancellationRequest,
} from '@shared/contracts/policy.contract';
import type { PoliciesService } from '../services/policies.service';
import { parse } from '../../core/middlewares';
import { idempotencyKeyHeader } from '../../core/schemas';
import {
  policyDetailsQuery,
  policyIdParam,
  versionParam,
  policySearchQuery,
  premiumMovementsQuery,
} from '../validators/policies.validation';

/**
 * HTTP in, HTTP out. The body arrives validated (policies.routes.ts); path,
 * query and the Idempotency-Key header are validated here.
 */
export class PoliciesController {
  constructor(private readonly policies: PoliciesService) {}

  readonly search = async (req: Request, res: Response) => {
    res.json(await this.policies.search(callerOf(res), parse(policySearchQuery, req.query)));
  };

  readonly findById = async (req: Request, res: Response) => {
    const query = parse(policyDetailsQuery, req.query);
    res.json(await this.policies.findById(callerOf(res), idOf(req), query));
  };

  readonly findMovements = async (req: Request, res: Response) => {
    const query = parse(premiumMovementsQuery, req.query);
    res.json(await this.policies.findMovements(callerOf(res), idOf(req), query));
  };

  readonly simulateEndorse = async (req: Request, res: Response) => {
    res.json(await this.policies.simulateEndorse(callerOf(res), idOf(req), req.body));
  };
  readonly simulateCancel = async (req: Request, res: Response) => {
    res.json(await this.policies.simulateCancel(callerOf(res), idOf(req), req.body));
  };
  readonly endorse = async (req: Request, res: Response) => {
    const result = await this.policies.endorse(
      callerOf(res),
      idOf(req),
      keyOf(req),
      req.body as EndorsePolicyRequest,
    );
    res.status(201).location(`/api/policies/${result.policyId}`).json(result);
  };

  readonly cancel = async (req: Request, res: Response) => {
    res.json(
      await this.policies.cancel(
        callerOf(res),
        idOf(req),
        keyOf(req),
        req.body as CancelPolicyRequest,
      ),
    );
  };

  readonly withdrawEndorsement = async (req: Request, res: Response) => {
    res.json(
      await this.policies.withdrawEndorsement(
        callerOf(res),
        idOf(req),
        parse(versionParam, req.params['version']),
        keyOf(req),
        req.body as WithdrawCancellationRequest,
      ),
    );
  };

  readonly withdrawCancellation = async (req: Request, res: Response) => {
    res.json(
      await this.policies.withdrawCancellation(
        callerOf(res),
        idOf(req),
        keyOf(req),
        req.body as WithdrawCancellationRequest,
      ),
    );
  };
}

function idOf(req: Request): string {
  return parse(policyIdParam, req.params['id']);
}

function keyOf(req: Request): string {
  return parse(idempotencyKeyHeader, req.get(HEADERS.idempotencyKey));
}
