import type { Request, Response } from 'express';

import { callerOf } from '../../auth';
import type { OperationReasonRequest } from '@shared/contracts/operations.contract';
import type { OperationsService } from '../services/operations.service';
import { parse } from '../../core/middlewares';
import {
  failedOutboxQuery,
  operationIdParam,
  stalledAggregatesQuery,
} from '../validators/operations.validation';

/**
 * HTTP in, HTTP out. The body arrives validated (operations.routes.ts); path
 * and query are validated here.
 */
export class OperationsController {
  constructor(private readonly operations: OperationsService) {}

  readonly outboxStatus = async (_req: Request, res: Response) => {
    res.json(await this.operations.outboxStatus(callerOf(res)));
  };

  readonly failedMessages = async (req: Request, res: Response) => {
    const query = parse(failedOutboxQuery, req.query);
    res.json(await this.operations.failedMessages(callerOf(res), query));
  };

  readonly replay = async (req: Request, res: Response) => {
    const eventId = parse(operationIdParam, req.params['eventId']);
    res.json(await this.operations.replay(callerOf(res), eventId, reasonOf(req)));
  };

  readonly stalledAggregates = async (req: Request, res: Response) => {
    const query = parse(stalledAggregatesQuery, req.query);
    res.json(await this.operations.stalledAggregates(callerOf(res), query));
  };

  readonly checkpoints = async (req: Request, res: Response) => {
    const aggregateId = parse(operationIdParam, req.params['aggregateId']);
    res.json(await this.operations.checkpoints(callerOf(res), aggregateId));
  };

  readonly rebuild = async (req: Request, res: Response) => {
    res.json(await this.operations.rebuild(callerOf(res), reasonOf(req)));
  };
}

function reasonOf(req: Request): OperationReasonRequest {
  return req.body as OperationReasonRequest;
}
