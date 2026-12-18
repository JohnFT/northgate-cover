export type PolicyAction = 'endorse' | 'cancel' | 'withdraw';
export const PATHS: Record<PolicyAction, string> = {
  endorse: '/endorsements',
  cancel: '/cancel',
  withdraw: '/cancellation/withdraw',
};
export interface PolicyFields {
  reason: string;
  notes: string;
  insuredValue: number | null;
  effectiveDate: string;
}
export function commandBody(action: PolicyAction, fields: PolicyFields) {
  const reason = fields.reason.trim();
  if (!reason) return null;
  if (action === 'cancel') {
    const combined = fields.notes.trim() ? reason + ' — ' + fields.notes.trim() : reason;
    return combined.length <= 500 && fields.effectiveDate
      ? { effectiveDate: fields.effectiveDate, reason: combined }
      : null;
  }
  if (action === 'withdraw') return { reason };
  if (!fields.effectiveDate) return null;

  if (fields.insuredValue === null || !(fields.insuredValue > 0)) return null;
  return { insuredValue: fields.insuredValue, effectiveDate: fields.effectiveDate, reason };
}
