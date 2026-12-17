import { z } from 'zod';

import type { LoginRequest } from '@shared/contracts/session.contract';

import { text } from '../../core/schemas';

/** POST /api/auth/login body; limits match the backend's LoginRequest. */
export const loginBody = z.object({
  username: text(100),
  password: text(128),
}) satisfies z.ZodType<LoginRequest>;
