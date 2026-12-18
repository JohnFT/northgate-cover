import { z } from 'zod';

import type {
  FailedOutboxQuery,
  OperationReasonRequest,
  StalledAggregatesQuery,
} from '@shared/contracts/operations.contract';

import { definedOnly, idParam, integerQueryParam, text } from '../../core/schemas';

// Limits match the backend; it still validates everything.

/** GET /api/operations/outbox/failed query. */
export const failedOutboxQuery = z
  .object({ limit: integerQueryParam(1, 200) })
  .transform(definedOnly) satisfies z.ZodType<FailedOutboxQuery>;

/** GET /api/operations/projections/stalled query. */
export const stalledAggregatesQuery = z
  .object({ limit: integerQueryParam(1, 500) })
  .transform(definedOnly) satisfies z.ZodType<StalledAggregatesQuery>;

/** Body of replay and rebuild: the operator's justification, audited by the backend. */
export const operationReasonBody = z.object({
  reason: text(500),
}) satisfies z.ZodType<OperationReasonRequest>;

/** :eventId and :aggregateId path parameters, normalized to lower case. */
export const operationIdParam = idParam();
