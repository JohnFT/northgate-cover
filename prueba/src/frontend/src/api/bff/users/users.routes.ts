import { Router } from 'express';

import { requirePermissions as can } from '../auth';
import { validateBody as body } from '../core/middlewares';
import type { UsersController } from './controllers/users.controller';
import { createUserBody } from './validators/users.validation';

/** Backend permissions. They shape the UI; the backend authorizes every call again. */
export const USER_PERMISSIONS = {
  create: 'USER_CREATE',
  createCredentials: 'CREDENTIALS_CREATE',
  assignRoles: 'ROLE_ASSIGN',
} as const;

const P = USER_PERMISSIONS;

/**
 * Mounted at /api/users, already behind CSRF (all of /api) and authenticate
 * (this module). Each endpoint adds only what is its own: permission and body.
 */
export function usersRoutes(controller: UsersController): Router {
  return Router()
    .get('/roles', can(P.assignRoles), controller.roles)
    .post(
      '/',
      can(P.create, P.createCredentials, P.assignRoles),
      body(createUserBody),
      controller.create,
    );
}
