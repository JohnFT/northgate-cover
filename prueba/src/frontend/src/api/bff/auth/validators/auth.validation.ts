import { BACKEND_NAMES } from '@shared/contracts/session.contract';
import { z } from 'zod';

import type {
  ChangePasswordRequest,
  ForgotPasswordRequest,
  LoginRequest,
} from '@shared/contracts/session.contract';

import { text } from '../../core/schemas';

/** POST /api/auth/login body; limits match the backend's LoginRequest (username or email). */
export const loginBody = z.object({
  username: text(254),
  password: text(128),
  backend: z.enum(BACKEND_NAMES).optional(),
}) satisfies z.ZodType<LoginRequest>;

/**
 * POST /api/auth/change-password body; limits match the backend's
 * ChangePasswordRequest. The backend checks the password policy and reuse.
 */
export const changePasswordBody = z.object({
  currentPassword: text(128),
  newPassword: text(128),
}) satisfies z.ZodType<ChangePasswordRequest>;

/** POST /api/auth/forgot-password body: username or email, as the user typed it. */
export const forgotPasswordBody = z.object({
  login: text(254),
}) satisfies z.ZodType<ForgotPasswordRequest>;
