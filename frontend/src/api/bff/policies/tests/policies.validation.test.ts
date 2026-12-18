import { describe, expect, it } from 'vitest';

import { parse } from '../../core/middlewares';
import { BffError } from '../../shared/errors';
import {
  cancelPolicyBody,
  endorsePolicyBody,
  policyDetailsQuery,
  policySearchQuery,
  premiumMovementsQuery,
  withdrawCancellationBody,
} from '../validators/policies.validation';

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

describe('policy validators', () => {
  it('parses the search query: numbers, empty and unknown parameters dropped', () => {
    const quoteId = 'a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11';
    expect(
      parse(policySearchQuery, {
        status: 'CANCELLATION_SCHEDULED',
        policyNumber: 'POL-2027-000123',
        businessName: '',
        quoteId,
        asOf: '2027-03-15',
        page: '1',
        other: 'x',
      }),
    ).toEqual({
      status: 'CANCELLATION_SCHEDULED',
      policyNumber: 'POL-2027-000123',
      quoteId,
      asOf: '2027-03-15',
      page: 1,
    });
    expect(parse(policyDetailsQuery, {})).toEqual({});
    expect(parse(premiumMovementsQuery, { size: '100' })).toEqual({ size: 100 });
  });

  it('rejects invalid queries and names the parameter', () => {
    expect(rejected(() => parse(policySearchQuery, { status: 'OPEN' }))).toContain('status');
    expect(rejected(() => parse(policySearchQuery, { businessType: 'CASINO' }))).toContain(
      'businessType',
    );
    expect(rejected(() => parse(policySearchQuery, { businessName: 'x'.repeat(101) }))).toContain(
      'businessName',
    );
    expect(rejected(() => parse(policySearchQuery, { quoteId: 'nope' }))).toContain('quoteId');
    expect(rejected(() => parse(policyDetailsQuery, { asOf: '2027-02-30' }))).toContain('asOf');
    expect(
      rejected(() => parse(policyDetailsQuery, { asOf: ['2027-01-01', '2027-01-02'] })),
    ).toContain('must not be repeated');
    expect(rejected(() => parse(premiumMovementsQuery, { size: '101' }))).toContain('size');
  });

  it('validates command bodies and drops unknown fields', () => {
    const endorsement = { insuredValue: 300000, effectiveDate: '2027-06-01', reason: 'New oven' };
    expect(parse(endorsePolicyBody, { ...endorsement, premium: 1 })).toEqual(endorsement);
    expect(rejected(() => parse(endorsePolicyBody, { ...endorsement, insuredValue: 0 }))).toContain(
      'insuredValue',
    );
    expect(
      rejected(() => parse(endorsePolicyBody, { ...endorsement, insuredValue: '300000' })),
    ).toContain('insuredValue');

    expect(rejected(() => parse(cancelPolicyBody, { reason: 'Closed' }))).toContain(
      'effectiveDate',
    );
    expect(
      rejected(() => parse(cancelPolicyBody, { effectiveDate: '2027-09-01', reason: '  ' })),
    ).toContain('reason');
    expect(rejected(() => parse(withdrawCancellationBody, { reason: 'x'.repeat(501) }))).toContain(
      'reason',
    );
  });
});
