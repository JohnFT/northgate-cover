import type { Request, Response } from 'express';

import { callerOf } from '../../auth';
import { HEADERS } from '../../shared/constants';
import type { CreateUserRequest } from '@shared/contracts/user.contract';
import type { UsersService } from '../services/users.service';
import { parse } from '../../core/middlewares';
import { idempotencyKeyHeader } from '../../core/schemas';

/** HTTP in, HTTP out. The body arrives validated (users.routes.ts). */
export class UsersController {
  constructor(private readonly users: UsersService) {}

  readonly roles = async (_req: Request, res: Response) => {
    res.json(await this.users.roles(callerOf(res)));
  };

  readonly create = async (req: Request, res: Response) => {
    const key = parse(idempotencyKeyHeader, req.get(HEADERS.idempotencyKey));
    const created = await this.users.create(callerOf(res), key, req.body as CreateUserRequest);
    res.status(201).location(`/api/users/${created.userId}`).json(created);
  };
}
