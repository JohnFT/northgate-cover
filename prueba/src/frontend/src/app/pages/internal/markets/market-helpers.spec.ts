import { HttpErrorResponse } from '@angular/common/http';
import { decimal, utc, failureOf, groupByCurrency } from './market-helpers';

it('accepts decimal commas and rejects blank or nonfinite values', () => {
  expect(decimal(' 1,10 ')).toBe(1.1);
  expect(decimal(' ')).toBeNull();
  expect(decimal('Infinity')).toBeNull();
});
it('reads local period inputs as UTC', () => {
  expect(utc('2026-12-24T09:00')).toBe('2026-12-24T09:00:00.000Z');
  expect(utc('invalid')).toBeUndefined();
  expect(utc('')).toBeUndefined();
});
it('prioritizes activation codes over status and preserves detail', () => {
  expect(
    failureOf(
      new HttpErrorResponse({
        status: 400,
        error: { code: 'MARKET_ACTIVATION_OVERLAP', detail: 'period' },
      }),
    ),
  ).toEqual({ key: 'overlap', detail: 'period' });
  expect(failureOf(new HttpErrorResponse({ status: 403 })).key).toBe('permissions');
  expect(failureOf(null).key).toBe('unconfirmed');
});
it('starts with no currencies while loading', () => expect(groupByCurrency(undefined)).toEqual([]));
