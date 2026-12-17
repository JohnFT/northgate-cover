import { z } from 'zod';

import type { ChangePasswordRequest, LoginRequest } from '@shared/contracts/session.contract';

import { text } from '../../core/schemas';

/** POST /api/auth/login body; limits match the backend's LoginRequest. */
export const loginBody = z.object({
  username: text(100),
  password: text(128),
}) satisfies z.ZodType<LoginRequest>;

/**
 * POST /api/auth/change-password body; limits match the backend's
 * ChangePasswordRequest. The backend checks the password policy and reuse.
 */
export const changePasswordBody = z.object({
  currentPassword: text(128),
  newPassword: text(128),
}) satisfies z.ZodType<ChangePasswordRequest>;
