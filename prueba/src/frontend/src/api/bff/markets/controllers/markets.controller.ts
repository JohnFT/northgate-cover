import type { Request, Response } from 'express';

import { callerOf } from '../../auth';
import type {
  CreateMarketVersionRequest,
  EndMarketPeriodRequest,
  ScheduleMarketPeriodRequest,
} from '@shared/contracts/market.contract';
import type { MarketsService } from '../services/markets.service';
import { parse } from '../../core/middlewares';
import { marketPeriodIdParam } from '../validators/markets.validation';

/** HTTP in, HTTP out. Bodies arrive validated (markets.routes.ts); the path is validated here. */
export class MarketsController {
  constructor(private readonly markets: MarketsService) {}

  readonly overview = async (_req: Request, res: Response) => {
    res.json(await this.markets.overview(callerOf(res)));
  };

  readonly createVersion = async (req: Request, res: Response) => {
    const body = req.body as CreateMarketVersionRequest;
    res.status(201).json(await this.markets.createVersion(callerOf(res), body));
  };

  readonly schedule = async (req: Request, res: Response) => {
    const body = req.body as ScheduleMarketPeriodRequest;
    res.status(201).json(await this.markets.schedule(callerOf(res), body));
  };

  readonly end = async (req: Request, res: Response) => {
    const id = parse(marketPeriodIdParam, req.params['id']);
    res.json(await this.markets.end(callerOf(res), id, req.body as EndMarketPeriodRequest));
  };

  readonly cancel = async (req: Request, res: Response) => {
    const id = parse(marketPeriodIdParam, req.params['id']);
    await this.markets.cancel(callerOf(res), id);
    res.status(204).end();
  };
}
