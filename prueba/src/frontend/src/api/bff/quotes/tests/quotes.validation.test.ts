import { describe, expect, it } from 'vitest';

import { parse } from '../../core/middlewares';
import { idempotencyKeyHeader } from '../../core/schemas';
import { BffError } from '../../shared/errors';
import {
  simulationBody,
  createQuoteBody,
  quoteIdParam,
  quoteSearchQuery,
} from '../validators/quotes.validation';

const validQuote = {
  businessName: 'Trattoria Roma',
  businessIdType: 'VAT',
  businessIdNumber: 'ES1234',
  businessType: 'RESTAURANT',
  insuredValue: 250000,
  startDate: '2027-01-01',
  validityDays: 15,
  reason: 'Walk-in customer',
};

function rejected(run: () => unknown): string {
  try {
    run();
  } catch (error) {
    expect(error).toBeInstanceOf(BffError);
    expect((error as BffError).status).toBe(400);
    return (error as BffError).message;
  }
  throw new Error('expected a validation error');
}

describe('quote validators', () => {
  it('normalizes the create body: unknown fields dropped, null validityDays not sent', () => {
    expect(parse(createQuoteBody, { ...validQuote, premium: 1 })).toEqual(validQuote);
    const { validityDays: _, ...withoutValidity } = validQuote;
    expect(parse(createQuoteBody, { ...validQuote, validityDays: null })).toEqual(withoutValidity);
  });

  it('rejects invalid create bodies and names the field', () => {
    expect(
      rejected(() => parse(createQuoteBody, { ...validQuote, businessName: '   ' })),
    ).toContain('businessName');
    expect(
      rejected(() => parse(createQuoteBody, { ...validQuote, businessType: 'CASINO' })),
    ).toContain('businessType');
    expect(rejected(() => parse(createQuoteBody, { ...validQuote, insuredValue: 0 }))).toContain(
      'insuredValue',
    );
    expect(rejected(() => parse(createQuoteBody, { ...validQuote, insuredValue: '10' }))).toContain(
      'insuredValue',
    );
    expect(
      rejected(() => parse(createQuoteBody, { ...validQuote, startDate: '2026-02-30' })),
    ).toContain('startDate');
    expect(rejected(() => parse(createQuoteBody, { ...validQuote, validityDays: 31 }))).toContain(
      'validityDays',
    );
    expect(
      rejected(() => parse(createQuoteBody, { ...validQuote, reason: 'x'.repeat(501) })),
    ).toContain('reason');
    expect(rejected(() => parse(createQuoteBody, null))).not.toBe('');
  });

  it('parses the search query: numbers, empty and unknown parameters dropped', () => {
    expect(
      parse(quoteSearchQuery, {
        status: 'OPEN',
        page: '2',
        size: '20',
        status2: 'x',
        businessName: '',
      }),
    ).toEqual({
      status: 'OPEN',
      page: 2,
      size: 20,
    });
    expect(parse(quoteSearchQuery, {})).toEqual({});
  });

  it('validates each repeated or comma-separated review status', () => {
    const statuses = ['APPROVED', 'REJECTED'];
    for (const reviewStatus of [statuses, statuses.join(',')]) {
      expect(parse(quoteSearchQuery, { reviewStatus })).toEqual({ reviewStatus: statuses });
    }
    expect(rejected(() => parse(quoteSearchQuery, { reviewStatus: 'APPROVED,UNKNOWN' }))).toContain(
      'reviewStatus',
    );
  });

  it('rejects repeated, out-of-range or non-integer query parameters', () => {
    expect(rejected(() => parse(quoteSearchQuery, { status: ['OPEN', 'ISSUED'] }))).toContain(
      'must not be repeated',
    );
    expect(rejected(() => parse(quoteSearchQuery, { page: '1.5' }))).toContain('page');
    expect(rejected(() => parse(quoteSearchQuery, { page: 'abc' }))).toContain('page');
    expect(rejected(() => parse(quoteSearchQuery, { size: '101' }))).toContain('size');
    expect(rejected(() => parse(quoteSearchQuery, { reviewStatus: 'MAYBE' }))).toContain(
      'reviewStatus',
    );
  });

  it('lower-cases the quote id and requires UUIDs', () => {
    expect(parse(quoteIdParam, 'A0EEBC99-9C0B-4EF8-BB6D-6BB9BD380A11')).toBe(
      'a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11',
    );
    rejected(() => parse(quoteIdParam, 'not-a-uuid'));
    rejected(() => parse(idempotencyKeyHeader, undefined));
  });
});

it('validates simulation type, bounds and finite positive amounts', () => {
  const body = { businessType: 'OFFICE', insuredValues: Array(20).fill(10000) };
  expect(parse(simulationBody, { ...body, premium: 999 })).toEqual(body);
  expect(simulationBody.safeParse({ ...body, businessType: 'INVALID' }).success).toBe(false);
  for (const insuredValues of [[], Array(21).fill(1), [Infinity], [NaN], [-1], [0], ['10000']]) {
    expect(simulationBody.safeParse({ ...body, insuredValues }).success).toBe(false);
  }
});

it('checks company identification length and currency', () => {
  for (const [businessIdType, businessIdNumber] of [
    ['NIT', '900123456-7'],
    ['NIT', '1'],
    ['EIN', 'abc 123'],
    ['VAT', 'es1234'],
    ['OTHER', 'x'.repeat(20)],
  ]) {
    expect(
      createQuoteBody.safeParse({
        ...validQuote,
        businessIdType,
        businessIdNumber,
        currency: 'COP',
      }).success,
    ).toBe(true);
  }
  for (const fields of [
    { businessIdNumber: 'x'.repeat(21) },
    { businessIdNumber: '   ' },
    { businessIdNumber: undefined },
    { currency: 'EU' },
  ]) {
    expect(createQuoteBody.safeParse({ ...validQuote, ...fields }).success).toBe(false);
  }
});
