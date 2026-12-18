import { z } from 'zod';

import { BUSINESS_TYPES } from '@shared/contracts/common.contract';
import {
  BUSINESS_ID_TYPES,
  normalizedBusinessId,
  QUOTE_REVIEW_STATUSES,
  QUOTE_STATUSES,
  type QuoteSimulationRequest,
  type CreateQuoteRequest,
  type QuoteDecisionRequest,
  type QuoteSearchQuery,
} from '@shared/contracts/quote.contract';

import {
  definedOnly,
  idParam,
  integerQueryParam,
  isoDate,
  queryParam,
  text,
} from '../../core/schemas';

// Limits match the backend's request records; the backend still validates everything.
// `satisfies` keeps each schema in step with its contract in src/shared.

export const simulationBody = z.object({
  currency: z
    .string()
    .regex(/^[A-Z]{3}$/)
    .optional(),
  businessType: z.enum(BUSINESS_TYPES),
  insuredValues: z.array(z.number().positive().finite()).min(1).max(20),
}) satisfies z.ZodType<QuoteSimulationRequest>;

/** POST /api/quotes body. validityDays null or absent → not sent. */
export const createQuoteBody = z
  .object({
    businessName: text(255),
    businessIdType: z.enum(BUSINESS_ID_TYPES),
    businessIdNumber: z.string(),
    currency: z
      .string()
      .regex(/^[A-Z]{3}$/)
      .optional(),
    businessType: z.enum(BUSINESS_TYPES),
    insuredValue: z.number({ error: 'must be a number' }).positive().finite(),
    startDate: isoDate(),
    validityDays: z.number().int().min(1).max(30).nullish(),
    reason: text(500),
  })
  .transform((d, ctx) => {
    const businessIdNumber = normalizedBusinessId(d.businessIdNumber);
    if (!businessIdNumber) {
      ctx.addIssue({
        code: 'custom',
        path: ['businessIdNumber'],
        message: 'Invalid company identification',
      });
      return z.NEVER;
    }
    return { ...d, businessIdNumber };
  })
  .transform(({ validityDays, ...rest }) =>
    validityDays == null ? rest : { ...rest, validityDays },
  ) satisfies z.ZodType<CreateQuoteRequest>;

/** Body of approve, reject and issue. */
export const quoteDecisionBody = z.object({
  reason: text(500),
}) satisfies z.ZodType<QuoteDecisionRequest>;

/** GET /api/quotes query; unknown parameters are dropped. */
export const quoteSearchQuery = z
  .object({
    readyToIssue: queryParam()
      .pipe(z.enum(['true', 'false']).optional())
      .transform((v) => (v === undefined ? undefined : v === 'true')),
    status: queryParam().pipe(z.enum(QUOTE_STATUSES).optional()),
    reviewStatus: z.preprocess(
      (value) => (value === '' ? undefined : value),
      z
        .union([z.string(), z.array(z.string())])
        .transform((value) =>
          [value].flat().flatMap((part) => part.split(',').map((s) => s.trim())),
        )
        .pipe(z.array(z.enum(QUOTE_REVIEW_STATUSES)).min(1))
        .optional(),
    ),
    businessType: queryParam().pipe(z.enum(BUSINESS_TYPES).optional()),
    businessIdNumber: queryParam().pipe(z.string().max(20).optional()),
    businessName: queryParam().pipe(z.string().max(255).optional()),
    page: integerQueryParam(0, Number.MAX_SAFE_INTEGER),
    size: integerQueryParam(1, 100),
  })
  .transform(definedOnly) satisfies z.ZodType<QuoteSearchQuery>;

/** :id path parameter, normalized to lower case. */
export const quoteIdParam = idParam();
