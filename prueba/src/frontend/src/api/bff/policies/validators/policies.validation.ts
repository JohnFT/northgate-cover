import { z } from 'zod';
export const versionParam = z
  .string()
  .regex(/^[1-9]\d*$/)
  .transform(Number)
  .pipe(z.int());

import { BUSINESS_TYPES } from '@shared/contracts/common.contract';
import {
  POLICY_STATUSES,
  type CancelPolicyRequest,
  type EndorsePolicyRequest,
  type PolicyDetailsQuery,
  type PolicySearchQuery,
  type PremiumMovementsQuery,
  type WithdrawCancellationRequest,
} from '@shared/contracts/policy.contract';

import {
  definedOnly,
  idParam,
  integerQueryParam,
  isoDate,
  queryParam,
  text,
  uuid,
} from '../../core/schemas';

// Limits match the backend's request records and query parameters (text
// filters at most 100 characters); the backend still validates everything.
// `satisfies` keeps each schema in step with its contract in src/shared.

const page = integerQueryParam(0, Number.MAX_SAFE_INTEGER);
const size = integerQueryParam(1, 100);
const asOf = queryParam().pipe(isoDate().optional());

/** GET /api/policies query; unknown parameters are dropped. */
export const policySearchQuery = z
  .object({
    status: queryParam().pipe(z.enum(POLICY_STATUSES).optional()),
    policyNumber: queryParam().pipe(z.string().max(100).optional()),
    businessName: queryParam().pipe(z.string().max(100).optional()),
    businessType: queryParam().pipe(z.enum(BUSINESS_TYPES).optional()),
    quoteId: queryParam().pipe(uuid().optional()),
    asOf,
    page,
    size,
  })
  .transform(definedOnly) satisfies z.ZodType<PolicySearchQuery>;

/** GET /api/policies/:id query. */
export const policyDetailsQuery = z
  .object({ asOf })
  .transform(definedOnly) satisfies z.ZodType<PolicyDetailsQuery>;

/** GET /api/policies/:id/movements query. */
export const premiumMovementsQuery = z
  .object({ page, size })
  .transform(definedOnly) satisfies z.ZodType<PremiumMovementsQuery>;

/** POST /api/policies/:id/endorsements body. */
export const endorsePolicyBody = z.object({
  insuredValue: z.number({ error: 'must be a number' }).positive().finite(),
  effectiveDate: isoDate(),
  reason: text(500),
}) satisfies z.ZodType<EndorsePolicyRequest>;

/** POST /api/policies/:id/cancel body. */
export const cancelPolicyBody = z.object({
  effectiveDate: isoDate(),
  reason: text(500),
}) satisfies z.ZodType<CancelPolicyRequest>;

/** POST /api/policies/:id/cancellation/withdraw body. */
export const withdrawCancellationBody = z.object({
  reason: text(500),
}) satisfies z.ZodType<WithdrawCancellationRequest>;

/** :id path parameter, normalized to lower case. */
export const policyIdParam = idParam();

export const simulateEndorseBody = endorsePolicyBody.omit({ reason: true });

export const simulateCancelBody = cancelPolicyBody.omit({ reason: true });
