import { signal, type WritableSignal } from '@angular/core';

import { BUSINESS_TYPES, type BusinessType } from '@shared/contracts/common.contract';
import type { CreateMarketVersionRequest, MarketVersion } from '@shared/contracts/market.contract';

import { decimal } from './market-helpers';
const VALUE_FIELDS = [
  'minimumInsuredValue',
  'maximumInsuredValue',
  'minimumPremium',
  'riskLoadingThreshold',
  'manualReviewThreshold',
] as const;
type ValueField = (typeof VALUE_FIELDS)[number];
export class VersionEditor {
  readonly businessTypes = BUSINESS_TYPES;
  readonly valueFields = VALUE_FIELDS;
  // Version form: text as typed (decimal comma accepted), parsed on submit
  readonly versionForm = {
    marketId: signal(''),
    currency: signal(''),
    minimumInsuredValue: signal(''),
    maximumInsuredValue: signal(''),
    minimumPremium: signal(''),
    riskLoadingThreshold: signal(''),
    riskLoadingFactor: signal(''),
    manualReviewThreshold: signal(''),
    rates: Object.fromEntries(BUSINESS_TYPES.map((type) => [type, signal('')])) as Record<
      BusinessType,
      WritableSignal<string>
    >,
  };
  protected fillVersion(base: MarketVersion | null) {
    const f = this.versionForm;
    f.marketId.set(base?.marketId ?? '');
    f.currency.set(base?.currency ?? '');
    for (const field of VALUE_FIELDS) f[field].set(base ? String(base[field]) : '');
    f.riskLoadingFactor.set(base ? String(base.riskLoadingFactor) : '1.10');
    for (const type of BUSINESS_TYPES) f.rates[type].set(base ? String(base.rates[type]) : '');
  } /** The request, 'required' when something is missing, or the name of an invalid field. */
  protected versionRequest(): CreateMarketVersionRequest | string {
    const f = this.versionForm;
    const marketId = f.marketId().trim().toUpperCase();
    const currency = f.currency().trim().toUpperCase();
    const texts = [
      marketId,
      currency,
      f.riskLoadingFactor(),
      ...VALUE_FIELDS.map((field) => f[field]()),
      ...BUSINESS_TYPES.map((type) => f.rates[type]()),
    ];
    if (texts.some((value) => value.trim() === '')) return 'required';
    const values = {} as Record<ValueField | 'riskLoadingFactor', number>;
    for (const field of [...VALUE_FIELDS, 'riskLoadingFactor'] as const) {
      const value = decimal(f[field]());
      if (value === null || value <= 0) return field;
      values[field] = value;
    }
    const rates = {} as Record<BusinessType, number>;
    for (const type of BUSINESS_TYPES) {
      const value = decimal(f.rates[type]());
      if (value === null || value <= 0) return type;
      rates[type] = value;
    }
    return { marketId, currency, ...values, rates };
  }
}
