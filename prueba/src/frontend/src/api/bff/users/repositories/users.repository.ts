import type { components } from '../../core/backend-api';
import type { HttpClient } from '../../core/http-client';
import type { Caller } from '../../shared/caller';
import {
  ROLES,
  type CreatedUserView,
  type CreateUserRequest,
  type RoleView,
} from '@shared/contracts/user.contract';

/**
 * The backend's /api/roles and /api/users (Bearer token). Creation forwards
 * the browser's Idempotency-Key, so a retry is replayed instead of creating
 * the user twice. Its 4xx Problem Details (409 USER_ALREADY_EXISTS) reach the
 * browser unchanged.
 */
export class UsersRepository {
  constructor(private readonly backend: HttpClient) {}

  async roles(caller: Caller): Promise<readonly RoleView[]> {
    const roles = await this.backend.get<RoleDto[]>(caller, '/api/roles');
    // In the contract's order (least to most access)
    return [...roles]
      .sort((a, b) => ROLES.indexOf(a.role) - ROLES.indexOf(b.role))
      .map(({ role, permissions }) => ({ role, permissions: [...permissions] }));
  }

  async create(
    caller: Caller,
    idempotencyKey: string,
    request: CreateUserRequest,
  ): Promise<CreatedUserView> {
    const { role, ...user } = request;
    const body: CreateUserDto = { ...user, roles: [role] };
    const created = await this.backend.post<CreatedUserDto>(caller, '/api/users', body, {
      idempotencyKey,
    });
    return {
      userId: created.userId,
      username: created.username,
      email: created.email,
      role: created.roles[0] ?? role,
      initialPasswordExpiresAt: created.initialPasswordExpiresAt,
    };
  }
}

type RoleDto = components['schemas']['RoleResponse'];
type CreateUserDto = components['schemas']['CreateUserRequest'];
type CreatedUserDto = components['schemas']['CreateUserResponse'];
