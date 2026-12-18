import { z } from 'zod';

import {
  ID_NUMBER_PATTERN,
  ROLES,
  USERNAME_PATTERN,
  type CreateUserRequest,
} from '@shared/contracts/user.contract';

import { text } from '../../core/schemas';

// Limits match the backend's CreateUserRequest; the backend still validates everything.

/** POST /api/users body. Text is trimmed; the email is sent as typed (the backend normalizes it). */
export const createUserBody = z.object({
  username: z
    .string({ error: 'is required' })
    .trim()
    .regex(USERNAME_PATTERN, 'must be 3 to 100 letters, digits, dots, hyphens or underscores'),
  email: z
    .string({ error: 'is required' })
    .trim()
    .max(254)
    .pipe(z.email('must be an email address')),
  firstName: text(100).transform((value) => value.trim()),
  lastName: text(100).transform((value) => value.trim()),
  idNumber: z
    .string({ error: 'is required' })
    .trim()
    .regex(ID_NUMBER_PATTERN, 'must be 4 to 50 letters, digits or hyphens'),
  roles: z
    .array(z.enum(ROLES))
    .min(1, 'choose at least one role')
    .transform((roles) => [...new Set(roles)]),
  reason: text(500),
}) satisfies z.ZodType<CreateUserRequest>;
