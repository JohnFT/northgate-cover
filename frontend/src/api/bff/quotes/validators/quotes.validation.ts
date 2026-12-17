import { z } from 'zod';

import {
  BUSINESS_TYPES,
  QUOTE_REVIEW_STATUSES,
  QUOTE_STATUSES,
  type CreateQuoteRequest,
  type QuoteDecisionRequest,
  type QuoteSearchQuery,
} from '@shared/contracts/quote.contract';

import {
  definedOnly,
  integerQueryParam,
  isoDate,
  queryParam,
  text,
  uuid,
} from '../../core/schemas';

// Limits match the backend's request records; the backend still validates everything.
// `satisfies` keeps each schema in step with its contract in src/shared.

/** POST /api/quotes body. validityDays null or absent → not sent. */
export const createQuoteBody = z
  .object({
    businessName: text(255),
    businessType: z.enum(BUSINESS_TYPES),
    insuredValue: z.number({ error: 'must be a number' }).positive().finite(),
    startDate: isoDate(),
    validityDays: z.number().int().min(1).max(30).nullish(),
    reason: text(500),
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
    status: queryParam().pipe(z.enum(QUOTE_STATUSES).optional()),
    reviewStatus: queryParam().pipe(z.enum(QUOTE_REVIEW_STATUSES).optional()),
    businessType: queryParam().pipe(z.enum(BUSINESS_TYPES).optional()),
    businessName: queryParam().pipe(z.string().max(255).optional()),
    page: integerQueryParam(0, Number.MAX_SAFE_INTEGER),
    size: integerQueryParam(1, 100),
  })
  .transform(definedOnly) satisfies z.ZodType<QuoteSearchQuery>;

/** :id path parameter, normalized to lower case. */
export const quoteIdParam = uuid().transform((id) => id.toLowerCase());

/** Idempotency-Key header: a UUID chosen by the browser, reused unchanged on retries. */
export const idempotencyKeyHeader = uuid();
