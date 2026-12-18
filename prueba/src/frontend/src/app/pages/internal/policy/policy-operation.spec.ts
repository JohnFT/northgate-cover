import { commandBody } from './policy-operation';

const fields = {
  reason: ' change ',
  notes: ' note ',
  effectiveDate: '2026-12-24',
  insuredValue: 100,
};
it('requires a positive value for endorsements', () => {
  expect(commandBody('endorse', fields)).toEqual({
    reason: 'change',
    effectiveDate: fields.effectiveDate,
    insuredValue: 100,
  });
  expect(commandBody('endorse', { ...fields, insuredValue: 0 })).toBeNull();
});
it('counts the separator and notes toward the cancellation limit', () => {
  expect(commandBody('cancel', fields)).toEqual({
    reason: 'change — note',
    effectiveDate: fields.effectiveDate,
  });
  expect(commandBody('cancel', { ...fields, notes: 'x'.repeat(492) })).toBeNull();
});
it('withdraws with only a trimmed reason', () => {
  expect(commandBody('withdraw', fields)).toEqual({ reason: 'change' });
  expect(commandBody('withdraw', { ...fields, reason: ' ' })).toBeNull();
});
