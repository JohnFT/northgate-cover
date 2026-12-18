import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { type QuoteSimulation } from '@shared/contracts/quote.contract';
import { EMPTY, Subject, catchError, of, switchMap, timer } from 'rxjs';

import { QuoteForm } from './quote-form';
import { premiumChart, rate } from './quote-helpers';
export class QuotePreview extends QuoteForm {
  protected readonly http = inject(HttpClient);
  protected readonly destroy = inject(DestroyRef);
  changeCurrency(currency: string) {
    this.dirty = true;
    this.selectMarket(currency);
    this.editIdentification.set(!this.normalizedId());
    this.errors.set({});
    this.requests.next(null);
    this.result.set(null);
    this.budget.set(null);
    this.minimum.set(null);
    const n = this.draft().insuredValue;
    if (n !== null) {
      this.change('insuredValue', Math.max(this.limits().min, Math.min(this.limits().max, n)));
      this.prepareOptions();
      this.recalculate(400);
    }
  }
  readonly result = signal<QuoteSimulation | null>(null);
  readonly values = signal<(number | null)[]>([]);
  readonly selected = signal(1);
  readonly letters = ['A', 'B', 'C'];
  readonly budget = signal<number | null>(null);
  readonly minimum = signal<number | null>(null);
  readonly simulationFailed = signal(false);
  readonly invalidValues = computed(() =>
    this.values().some(
      (n) => n === null || !Number.isFinite(n) || n < this.limits().min || n > this.limits().max,
    ),
  );
  protected readonly requests = new Subject<number | null>();
  readonly suggested = computed(() => {
    const options = this.result()?.options.slice(0, 3) ?? [];
    return options.reduce(
      (best, o, i) =>
        o.insuredValue >= (this.minimum() ?? 0) &&
        o.annualPremium <= (this.budget() ?? Infinity) &&
        (best < 0 || o.insuredValue > options[best].insuredValue)
          ? i
          : best,
      -1,
    );
  });
  readonly chart = computed(() => premiumChart(this.result()));
  readonly rate = rate;
  private readonly formats = computed(() =>
    [false, true].map(
      (compact) =>
        new Intl.NumberFormat(this.content()?.format.locale, {
          style: 'currency',
          currency: this.result()?.currency ?? this.market().currency,
          notation: compact ? 'compact' : 'standard',
          minimumFractionDigits: 0,
          maximumFractionDigits: compact ? 1 : 2,
        }),
    ),
  );
  money(n: number, compact = false) {
    return this.formats()[compact ? 1 : 0].format(n);
  }
  updateOption(i: number, n: number | null) {
    this.values.update((old) => old.map((v, j) => (j === i ? n : v)));
    this.recalculate(400);
  }
  recalculate(delay = 0) {
    this.result.set(null);
    this.simulationFailed.set(false);
    this.requests.next(this.invalidValues() ? null : delay);
  }
  private simulate() {
    const { min, max } = this.limits();
    const values = this.values().filter((n) => n !== null);
    const start = Math.max(min, Math.floor(Math.min(...values) / 2));
    const points = this.market().known
      ? Array.from({ length: 12 }, (_, i) => Math.round(start + ((max - start) * i) / 11))
      : [];
    return this.http
      .post<QuoteSimulation>('/api/quotes/simulations', {
        currency: this.draft().currency,
        businessType: this.draft().businessType,
        insuredValues: [...values, ...points],
      })
      .pipe(
        catchError((err: HttpErrorResponse) => {
          if (err.error?.code === 'UNSUPPORTED_CURRENCY') this.validation(err.error);
          this.simulationFailed.set(true);
          return EMPTY;
        }),
      );
  }
  protected originalValue = 0;
  protected prepareOptions() {
    const { min, max } = this.limits();
    const value = this.draft().insuredValue ?? min;
    this.originalValue = value;
    this.values.set(
      [0.8, 1, 1.2].map((m) => Math.max(min, Math.min(max, Math.round((value * m) / min) * min))),
    );
    this.selected.set(1);
  }
  constructor() {
    super();
    this.requests
      .pipe(
        switchMap((delay) =>
          delay === null
            ? EMPTY
            : (delay ? timer(delay) : of(0)).pipe(switchMap(() => this.simulate())),
        ),
        takeUntilDestroyed(this.destroy),
      )
      .subscribe((result) => {
        this.result.set(result);
        if (!this.catalog().markets.length) {
          this.fallbackMarket.set(result);
        }
      });
  }
}
