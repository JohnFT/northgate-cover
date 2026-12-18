import type { Request, Response } from 'express';

import { callerOf } from '../../auth';
import { HEADERS } from '../../shared/constants';
import type {
  QuoteSimulationRequest,
  CreateQuoteRequest,
  QuoteDecisionRequest,
} from '@shared/contracts/quote.contract';
import type { QuotesService } from '../services/quotes.service';
import { parse } from '../../core/middlewares';
import { idempotencyKeyHeader } from '../../core/schemas';
import { quoteIdParam, quoteSearchQuery } from '../validators/quotes.validation';

/**
 * HTTP in, HTTP out. The body arrives validated (quotes.routes.ts); path,
 * query and the Idempotency-Key header are validated here.
 */
export class QuotesController {
  constructor(private readonly quotes: QuotesService) {}

  readonly search = async (req: Request, res: Response) => {
    const search = parse(quoteSearchQuery, req.query);
    res.json(await this.quotes.search(callerOf(res), search));
  };

  readonly findById = async (req: Request, res: Response) => {
    res.json(await this.quotes.findById(callerOf(res), idOf(req)));
  };

  readonly markets = async (_req: Request, res: Response) => {
    res.json(await this.quotes.markets(callerOf(res)));
  };

  readonly simulate = async (req: Request, res: Response) => {
    res.json(await this.quotes.simulate(callerOf(res), req.body as QuoteSimulationRequest));
  };

  readonly create = async (req: Request, res: Response) => {
    const result = await this.quotes.create(
      callerOf(res),
      keyOf(req),
      req.body as CreateQuoteRequest,
    );
    res.status(201).location(`/api/quotes/${result.quoteId}`).json(result);
  };

  readonly approve = async (req: Request, res: Response) => {
    res.json(await this.quotes.approve(callerOf(res), idOf(req), keyOf(req), decisionOf(req)));
  };

  readonly reject = async (req: Request, res: Response) => {
    res.json(await this.quotes.reject(callerOf(res), idOf(req), keyOf(req), decisionOf(req)));
  };

  readonly issuePolicy = async (req: Request, res: Response) => {
    res
      .status(201)
      .json(await this.quotes.issuePolicy(callerOf(res), idOf(req), keyOf(req), decisionOf(req)));
  };
}

function idOf(req: Request): string {
  return parse(quoteIdParam, req.params['id']);
}

function keyOf(req: Request): string {
  return parse(idempotencyKeyHeader, req.get(HEADERS.idempotencyKey));
}

function decisionOf(req: Request): QuoteDecisionRequest {
  return req.body as QuoteDecisionRequest;
}
