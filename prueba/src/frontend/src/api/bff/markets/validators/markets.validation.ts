import { z } from 'zod';

import { BUSINESS_TYPES } from '@shared/contracts/common.contract';
import type {
  CreateMarketVersionRequest,
  EndMarketPeriodRequest,
  ScheduleMarketPeriodRequest,
} from '@shared/contracts/market.contract';

import { idParam } from '../../core/schemas';

// Shapes and obvious limits only; the backend validates the rules (min < max, overlaps...).

const positive = () => z.number({ error: 'must be a number' }).positive('must be greater than 0');
const instant = () => z.iso.datetime({ offset: true, error: 'must be a date-time (ISO 8601)' });

/** POST /api/markets/versions body. */
export const createMarketVersionBody = z.object({
  marketId: z
    .string({ error: 'is required' })
    .regex(/^[A-Z][A-Z0-9_]{2,49}$/, 'must be 3-50 upper-case letters, digits or _'),
  currency: z.string({ error: 'is required' }).regex(/^[A-Z]{3}$/, 'must be an ISO currency code'),
  minimumInsuredValue: positive(),
  maximumInsuredValue: positive(),
  minimumPremium: positive(),
  riskLoadingThreshold: positive(),
  riskLoadingFactor: z.number({ error: 'must be a number' }).min(1).max(5),
  manualReviewThreshold: positive(),
  rates: z.object(
    Object.fromEntries(BUSINESS_TYPES.map((type) => [type, positive()])) as {
      [K in (typeof BUSINESS_TYPES)[number]]: ReturnType<typeof positive>;
    },
  ),
}) satisfies z.ZodType<CreateMarketVersionRequest>;

/** POST /api/markets/periods body. */
export const scheduleMarketPeriodBody = z.object({
  marketId: z.string({ error: 'is required' }).min(1).max(50),
  version: z.number({ error: 'must be a number' }).int().positive(),
  validFrom: instant().optional(),
  validTo: instant().optional(),
  replace: z.boolean().optional(),
}) satisfies z.ZodType<ScheduleMarketPeriodRequest>;

/** POST /api/markets/periods/:id/end body (may be empty). */
export const endMarketPeriodBody = z.object({
  endAt: instant().optional(),
}) satisfies z.ZodType<EndMarketPeriodRequest>;

/** :id path parameter. */
export const marketPeriodIdParam = idParam();
