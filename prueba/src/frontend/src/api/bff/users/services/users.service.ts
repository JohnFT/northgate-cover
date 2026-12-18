import type { Caller } from '../../shared/caller';
import type { CreatedUserView, CreateUserRequest, RoleView } from '@shared/contracts/user.contract';
import type { UsersRepository } from '../repositories/users.repository';

/** User administration use cases: each one is a single backend call today. */
export class UsersService {
  constructor(private readonly users: UsersRepository) {}

  roles(caller: Caller): Promise<readonly RoleView[]> {
    return this.users.roles(caller);
  }

  create(
    caller: Caller,
    idempotencyKey: string,
    request: CreateUserRequest,
  ): Promise<CreatedUserView> {
    return this.users.create(caller, idempotencyKey, request);
  }
}
