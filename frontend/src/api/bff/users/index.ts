import type { HttpClient } from '../core/http-client';
import { UsersController } from './controllers/users.controller';
import { usersOpenApi } from './docs/users.openapi';
import { UsersRepository } from './repositories/users.repository';
import { UsersService } from './services/users.service';
import { usersRoutes } from './users.routes';

export { USER_PERMISSIONS } from './users.routes';
export type { UsersService } from './services/users.service';

/** Wires the users module: repository → service → controller → router. */
export function createUsersModule({ backend }: { backend: HttpClient }) {
  const service = new UsersService(new UsersRepository(backend));

  return {
    router: usersRoutes(new UsersController(service)),
    service, // for SSR (the role catalog); never the repository
    openApi: usersOpenApi,
  };
}
