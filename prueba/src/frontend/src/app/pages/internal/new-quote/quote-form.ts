import { computed, signal } from '@angular/core';
import { BUSINESS_TYPES, type BusinessType } from '@shared/contracts/common.contract';
import {
  BUSINESS_ID_TYPES,
  normalizedBusinessId,
  type BusinessIdType,
  type QuoteMarkets,
  type QuoteSimulation,
} from '@shared/contracts/quote.contract';
import { fill } from '../../../core/content/format.pipes';
import { injectPageContent } from '../../../core/content/page-content';
import { ICONS } from '../../../shared/util/icons';

import { coverageEnd, iso } from './quote-helpers';
export const blank = {
  businessName: '',
  businessIdType: 'VAT' as BusinessIdType,
  businessIdNumber: '',
  currency: 'EUR',
  businessType: null as BusinessType | null,
  insuredValue: null as number | null,
  startDate: '',
  reason: '',
};
type Field = keyof typeof blank;
export class QuoteForm {
  protected dirty = false;
  readonly content = injectPageContent('record', (t) => t.titles.create);
  readonly idTouched = signal(false);
  readonly idTypes = BUSINESS_ID_TYPES;
  readonly catalog = signal<QuoteMarkets>({ defaultCurrency: 'EUR', markets: [] });
  protected manualId = false;
  readonly editIdentification = signal(false);
  readonly normalizedId = computed(() => normalizedBusinessId(this.draft().businessIdNumber));
  protected readonly fallbackMarket = signal<QuoteSimulation | null>(null);
  readonly market = computed(() => {
    const currency = this.draft().currency;
    const fallback = this.fallbackMarket();
    const m =
      this.catalog().markets.find((m) => m.currency === currency) ??
      (fallback?.currency === currency ? fallback : null);
    return {
      currency,
      known: !!m,
      months: m?.coverageMonths ?? 12,
      advanceDays: m?.startDateWindowDays ?? 60,
      min: m?.minimumInsuredValue ?? 1,
      max: m?.maximumInsuredValue ?? Number.MAX_SAFE_INTEGER,
      symbol:
        currency === 'EUR'
          ? '€'
          : currency === 'USD'
            ? 'US$'
            : currency === 'COP'
              ? 'COP $'
              : currency,
    };
  });
  chooseType(value: string) {
    this.manualId = true;
    this.change('businessIdType', value as BusinessIdType);
    this.errors.update((e) => ({ ...e, businessIdNumber: undefined }));
  }
  protected selectMarket(currency: string) {
    const businessIdType = currency === 'COP' ? 'NIT' : currency === 'USD' ? 'EIN' : 'VAT';
    this.draft.update((d) => ({
      ...d,
      currency,
      businessIdType: this.manualId ? d.businessIdType : businessIdType,
    }));
  }
  readonly types = BUSINESS_TYPES;
  readonly icons = ICONS;
  readonly step = signal(1);
  readonly draft = signal(blank);
  readonly failure = signal<'permissions' | 'invalid' | 'unknown' | null>(null);
  readonly errors = signal<Partial<Record<Field, string>>>({});
  readonly today: string;
  get latest() {
    const day = new Date(this.today);
    day.setUTCDate(day.getUTCDate() + this.market().advanceDays);
    return iso(day);
  }
  readonly businessValid = computed(() => {
    const { businessName, businessType } = this.draft();
    return (
      !!this.normalizedId() &&
      !!businessName.trim() &&
      businessName.trim().length <= 255 &&
      !!businessType
    );
  });
  readonly amountValid = computed(() => {
    const n = this.draft().insuredValue;
    return n !== null && n >= this.limits().min && n <= this.limits().max;
  });
  readonly dateValid = computed(() => {
    const date = this.draft().startDate;
    return date >= this.today && date <= this.latest && /^\d{4}-\d{2}-\d{2}$/.test(date);
  });
  readonly valid = computed(() => {
    const reason = this.draft().reason.trim();
    return (
      this.businessValid() &&
      this.amountValid() &&
      this.dateValid() &&
      !!reason &&
      reason.length <= 500
    );
  });
  readonly limits = this.market;
  constructor() {
    const now = new Date();
    const day = new Date(Date.UTC(now.getFullYear(), now.getMonth(), now.getDate()));
    this.today = iso(day);
  }
  change<K extends Field>(field: K, value: (typeof blank)[K]) {
    this.dirty = true;
    this.draft.update((d) => ({ ...d, [field]: value }));
    this.errors.update((e) => ({ ...e, [field]: undefined }));
    this.failure.set(null);
  }
  end(start: string) {
    return coverageEnd(start, this.market().months);
  }
  readonly detail = signal('');
  readonly range = computed(() => {
    const c = this.content();
    if (!c || !this.market().known) return '';
    const money = new Intl.NumberFormat(c.format.locale, {
      style: 'currency',
      currency: this.market().currency,
      maximumFractionDigits: 0,
    });
    return fill(c.texts.wizard.range, {
      min: money.format(this.limits().min),
      max: money.format(this.limits().max),
    });
  });
  validation(
    problem: {
      code?: string;
      detail?: string;
      errors?: { field?: string; message?: string }[];
    } | null,
  ) {
    const errors: Partial<Record<Field, string>> = {};
    if (Array.isArray(problem?.errors)) {
      for (const item of problem.errors) {
        if (item?.field && Object.hasOwn(blank, item.field) && typeof item.message === 'string')
          errors[item.field as Field] = item.message;
      }
    }
    const detail = typeof problem?.detail === 'string' ? problem.detail : '';
    this.detail.set(detail);
    const w = this.content()?.texts.wizard;
    if (problem?.code === 'INVALID_START_DATE')
      errors.startDate = w ? fill(w.dates, { min: this.today, max: this.latest }) : detail;
    if (problem?.code === 'INVALID_INSURED_VALUE') errors.insuredValue = this.range() || detail;
    if (problem?.code === 'INVALID_BUSINESS_ID') errors.businessIdNumber = w?.idError || detail;
    if (problem?.code === 'UNSUPPORTED_CURRENCY') errors.currency = w?.currencyError || detail;
    this.errors.set(errors);
    if (
      errors.businessIdNumber ||
      errors.businessIdType ||
      errors.businessName ||
      errors.businessType
    )
      this.step.set(1);
    else if (errors.currency || errors.insuredValue || errors.startDate) this.step.set(2);
    else if (!errors.reason) this.failure.set('invalid');
  }
}
