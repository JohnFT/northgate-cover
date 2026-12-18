import { z } from 'zod';

/** Reusable Zod building blocks for the modules' validators. */

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const ISO_DATE = /^\d{4}-\d{2}-\d{2}$/;

/** Required text, not blank, at most maxLength characters (kept as sent). */
export const text = (maxLength: number) =>
  z
    .string({ error: 'is required' })
    .max(maxLength, `must be at most ${maxLength} characters`)
    .refine((value) => value.trim().length > 0, 'is required');

/** Any UUID (any version), case-insensitive. */
export const uuid = () => z.string({ error: 'must be a UUID' }).regex(UUID, 'must be a UUID');

/** :id path parameter (any UUID), normalized to lower case. */
export const idParam = () => uuid().transform((id) => id.toLowerCase());

/** Idempotency-Key header: a UUID chosen by the browser, reused unchanged on retries. */
export const idempotencyKeyHeader = uuid();

/** A real calendar date, YYYY-MM-DD: 2026-02-30 is rejected. */
export const isoDate = () =>
  z.string({ error: 'must be a date (YYYY-MM-DD)' }).refine((value) => {
    const time = Date.parse(`${value}T00:00:00Z`);
    return (
      ISO_DATE.test(value) && !Number.isNaN(time) && new Date(time).toISOString().startsWith(value)
    );
  }, 'must be a date (YYYY-MM-DD)');

/**
 * One query parameter: absent or empty → undefined. A repeated parameter
 * (?status=a&status=b) arrives as an array and is invalid.
 */
export const queryParam = () =>
  z.preprocess(
    (value) => (value === '' ? undefined : value),
    z.string({ error: 'must not be repeated' }).optional(),
  );

/** An integer query parameter within [min, max]. */
export const integerQueryParam = (min: number, max: number) =>
  queryParam()
    .transform((value) => (value === undefined ? undefined : Number(value)))
    .pipe(z.number({ error: 'must be an integer' }).int().min(min).max(max).optional());

/** Drops undefined values, so only the parameters actually sent are forwarded. */
export function definedOnly<T extends object>(value: T): T {
  return Object.fromEntries(Object.entries(value).filter(([, v]) => v !== undefined)) as T;
}
