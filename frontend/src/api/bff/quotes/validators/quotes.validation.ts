import {
  BUSINESS_TYPES,
  CreateQuoteRequest,
  QUOTE_REVIEW_STATUSES,
  QUOTE_STATUSES,
  QuoteDecisionRequest,
  QuoteSearchQuery,
} from '@shared/contracts/quote.contract';
import { BffError } from '../../shared/errors';

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

/** Limits match the backend's request records; the backend still validates everything. */
export function validateCreateQuoteRequest(body: unknown): CreateQuoteRequest {
  const { businessName, businessType, insuredValue, startDate, validityDays, reason } =
    asRecord(body);
  if (!isText(businessName, 255)) {
    throw BffError.validation('businessName is required (at most 255 characters)');
  }
  if (!isOneOf(businessType, BUSINESS_TYPES)) {
    throw BffError.validation(`businessType must be one of ${BUSINESS_TYPES.join(', ')}`);
  }
  if (typeof insuredValue !== 'number' || !Number.isFinite(insuredValue) || insuredValue <= 0) {
    throw BffError.validation('insuredValue must be a positive number');
  }
  if (typeof startDate !== 'string' || !isDate(startDate)) {
    throw BffError.validation('startDate must be a date (YYYY-MM-DD)');
  }
  if (validityDays !== undefined && validityDays !== null && !isInteger(validityDays, 1, 30)) {
    throw BffError.validation('validityDays must be an integer from 1 to 30');
  }
  if (!isText(reason, 500)) {
    throw BffError.validation('reason is required (at most 500 characters)');
  }
  return {
    businessName,
    businessType,
    insuredValue,
    startDate,
    ...(typeof validityDays === 'number' ? { validityDays } : {}),
    reason,
  };
}

/** Body of approve, reject and issue. */
export function validateQuoteDecisionRequest(body: unknown): QuoteDecisionRequest {
  const { reason } = asRecord(body);
  if (!isText(reason, 500)) {
    throw BffError.validation('reason is required (at most 500 characters)');
  }
  return { reason };
}

/** Query of GET /api/quotes; unknown parameters are dropped. */
export function validateQuoteSearchQuery(query: Record<string, unknown>): QuoteSearchQuery {
  const status = single(query['status']);
  const reviewStatus = single(query['reviewStatus']);
  const businessType = single(query['businessType']);
  const businessName = single(query['businessName']);
  const page = single(query['page']);
  const size = single(query['size']);

  if (status !== undefined && !isOneOf(status, QUOTE_STATUSES)) {
    throw BffError.validation(`status must be one of ${QUOTE_STATUSES.join(', ')}`);
  }
  if (reviewStatus !== undefined && !isOneOf(reviewStatus, QUOTE_REVIEW_STATUSES)) {
    throw BffError.validation(`reviewStatus must be one of ${QUOTE_REVIEW_STATUSES.join(', ')}`);
  }
  if (businessType !== undefined && !isOneOf(businessType, BUSINESS_TYPES)) {
    throw BffError.validation(`businessType must be one of ${BUSINESS_TYPES.join(', ')}`);
  }
  if (businessName !== undefined && businessName.length > 255) {
    throw BffError.validation('businessName is at most 255 characters');
  }
  const pageNumber = page === undefined ? undefined : Number(page);
  if (pageNumber !== undefined && !isInteger(pageNumber, 0, Number.MAX_SAFE_INTEGER)) {
    throw BffError.validation('page must be an integer of 0 or more');
  }
  const sizeNumber = size === undefined ? undefined : Number(size);
  if (sizeNumber !== undefined && !isInteger(sizeNumber, 1, 100)) {
    throw BffError.validation('size must be an integer from 1 to 100');
  }
  return {
    ...(status !== undefined && { status }),
    ...(reviewStatus !== undefined && { reviewStatus }),
    ...(businessType !== undefined && { businessType }),
    ...(businessName !== undefined && { businessName }),
    ...(pageNumber !== undefined && { page: pageNumber }),
    ...(sizeNumber !== undefined && { size: sizeNumber }),
  };
}

export function validateQuoteId(value: unknown): string {
  if (typeof value !== 'string' || !UUID.test(value)) {
    throw BffError.validation('The quote id must be a UUID');
  }
  return value.toLowerCase();
}

export function validateIdempotencyKey(value: string | undefined): string {
  if (!value || !UUID.test(value)) {
    throw BffError.validation(
      'The Idempotency-Key header is required (a UUID, reused unchanged on retries)',
    );
  }
  return value;
}

function asRecord(body: unknown): Record<string, unknown> {
  return body !== null && typeof body === 'object' && !Array.isArray(body)
    ? (body as Record<string, unknown>)
    : {};
}

/** A repeated query parameter (?status=a&status=b) is invalid. */
function single(value: unknown): string | undefined {
  if (value === undefined || value === '') {
    return undefined;
  }
  if (typeof value !== 'string') {
    throw BffError.validation('Query parameters must not be repeated');
  }
  return value;
}

function isText(value: unknown, maxLength: number): value is string {
  return typeof value === 'string' && value.trim().length > 0 && value.length <= maxLength;
}

function isOneOf<T extends string>(value: unknown, allowed: readonly T[]): value is T {
  return typeof value === 'string' && (allowed as readonly string[]).includes(value);
}

function isInteger(value: unknown, min: number, max: number): value is number {
  return typeof value === 'number' && Number.isInteger(value) && value >= min && value <= max;
}

/** A real calendar date: 2026-02-30 is rejected. */
function isDate(value: string): boolean {
  const time = Date.parse(`${value}T00:00:00Z`);
  return (
    ISO_DATE.test(value) && !Number.isNaN(time) && new Date(time).toISOString().startsWith(value)
  );
}
