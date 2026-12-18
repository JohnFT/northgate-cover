import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, ActivatedRoute } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';
import { provideTestContent, settle } from '../../../core/content/content.testing';
import { NewQuote } from './new-quote';

const path = '/api/quotes';
const id = '11111111-1111-4111-8111-111111111111';
const source = {
  businessName: 'Studio',
  businessType: 'OFFICE',
  insuredValue: { amount: 10000, currency: 'EUR' },
};
async function render(permissions: string[] = [], from?: string) {
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      provideHttpClient(),
      provideHttpClientTesting(),
      provideTestContent(),
      {
        provide: AuthService,
        useValue: { user: () => null, hasPermission: (p: string) => permissions.includes(p) },
      },
      { provide: ActivatedRoute, useValue: { snapshot: { queryParams: { from } } } },
    ],
  });
  const fixture = TestBed.createComponent(NewQuote);
  const http = TestBed.inject(HttpTestingController);
  const root: HTMLElement = fixture.nativeElement;
  const wait = () => settle(fixture);
  http.expectOne(path + '/markets').flush({
    defaultCurrency: 'EUR',
    markets: [
      {
        currency: 'EUR',
        marketId: 'EXERCISE_EUR',
        marketVersion: 1,
        minimumInsuredValue: 10000,
        maximumInsuredValue: 2000000,
        minimumPremium: 150,
        riskLoadingThreshold: 500000,
        riskLoadingFactor: 1.1,
        manualReviewThreshold: 500000,
        rates: { OFFICE: 1.2, RETAIL_SHOP: 2.1, RESTAURANT: 3.4, WORKSHOP: 4.5 },
        startDateWindowDays: 60,
        coverageMonths: 12,
      },
      {
        currency: 'COP',
        minimumInsuredValue: 38000000,
        maximumInsuredValue: 7500000000,
        startDateWindowDays: 60,
        coverageMonths: 12,
      },
    ],
  });
  await wait();
  const detect = () => fixture.detectChanges();
  const input = (name: string) => root.querySelector<HTMLInputElement>('[name=' + name + ']')!;
  const type = (name: string, value: string) => {
    const el = input(name);
    el.value = value;
    el.dispatchEvent(new Event('input'));
    detect();
  };
  const next = () => root.querySelector<HTMLButtonElement>('button[type=submit]')!;
  const click = (label: string) => {
    Array.from(root.querySelectorAll('button'))
      .find((b) => b.textContent.trim() === label)!
      .click();
    detect();
  };
  const coverage = () => {
    type('businessName', ' Studio ');
    type('businessIdNumber', 'ES1234');
    input('businessType').click();
    detect();
    click('Continue');
  };
  const review = () => {
    coverage();
    type('insuredValue', '10000');
    type('startDate', input('startDate').min);
    click('Continue');
    const simulation = http.expectOne(path + '/simulations');
    click('Skip simulation');
    expect(simulation.cancelled).toBe(true);
    expect(next().disabled).toBe(true);
    type('reason', ' Request ');
  };
  const submit = () => {
    const form = root.querySelector('form')!;
    form.dispatchEvent(new Event('submit'));
    form.dispatchEvent(new Event('submit'));
    detect();
    return http.expectOne(path);
  };
  return {
    root,
    http,
    wait,
    detect,
    input,
    type,
    next,
    click,
    coverage,
    review,
    submit,
    page: fixture.componentInstance,
  };
}

it('gates each step, preserves edits, and prompts only after changes', async () => {
  const { page, root, next, coverage, type, input, click } = await render();
  expect(page.canLeave()).toBe(true);
  expect(root.querySelector('label .text-destructive')?.textContent).toBe('*');
  expect(root.querySelector('[role=alert]')).toBeNull();
  expect(next().disabled).toBe(true);
  coverage();
  const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
  expect(page.canLeave()).toBe(false);
  confirm.mockRestore();
  expect(window.dispatchEvent(new Event('beforeunload', { cancelable: true }))).toBe(false);
  for (const value of ['9999', '2000001']) {
    type('insuredValue', value);
    expect(root.querySelector('[role=alert]')).toBeTruthy();
  }
  type('insuredValue', '2000000');
  for (const date of ['2000-01-01', '2099-01-01']) {
    type('startDate', date);
    expect(next().disabled).toBe(true);
    expect(root.querySelector('[role=alert]')).toBeTruthy();
  }
  type('startDate', input('startDate').max);
  click('Continue');
  click('Skip simulation');
  type('reason', 'note');
  click('Back');
  click('Back');
  expect(input('insuredValue').value).toBe('€2,000,000');
  click('Back');
  expect(input('businessName').value).toBe(' Studio ');
  click('Continue');
  click('Continue');
  click('Skip simulation');
  expect(input('reason').value).toBe('note');
});

it('retries unknown outcomes with the same key and displays backend field errors', async () => {
  const { review, submit, root, type, detect } = await render();
  review();
  const first = submit();
  expect(first.request.method).toBe('POST');
  expect(first.request.body).toEqual({
    businessName: 'Studio',
    businessIdType: 'VAT',
    businessIdNumber: 'ES1234',
    currency: 'EUR',
    businessType: 'OFFICE',
    insuredValue: 10000,
    startDate: expect.any(String),
    reason: 'Request',
  });
  const key = first.request.headers.get('Idempotency-Key');
  expect(key).toBeTruthy();
  first.flush({}, { status: 502, statusText: 'Unknown' });
  detect();
  expect(root.textContent).toContain('may have been created');
  const retry = submit();
  expect(retry.request.headers.get('Idempotency-Key')).toBe(key);
  retry.flush(
    { errors: [{ field: 'reason', message: 'More detail needed' }] },
    { status: 400, statusText: 'Invalid' },
  );
  detect();
  expect(root.textContent).toContain('More detail needed');
  type('reason', 'Updated');
  expect(submit().request.headers.get('Idempotency-Key')).not.toBe(key);
});

it.each([
  ['NOT_REQUIRED', 'POLICY_ISSUE', true, false],
  ['NOT_REQUIRED', 'QUOTE_CREATE', false, false],
  ['PENDING', 'QUOTE_APPROVE', false, true],
  ['PENDING', 'POLICY_ISSUE', false, false],
] as const)('waits for projection %s with %s', async (reviewStatus, permission, issue, risk) => {
  const { review, submit, page, root, http, wait, click, detect } = await render([
    'QUOTE_READ',
    permission,
  ]);
  review();
  const req = submit();
  req.flush({ quoteId: id, aggregateVersion: 2 }, { status: 201, statusText: 'Created' });
  await wait();
  expect(page.canLeave()).toBe(true);
  const url = path + '/' + id;
  http.expectOne(url).flush({ projectedAggregateVersion: 1 });
  detect();
  expect(root.textContent).toContain('Saved — synchronizing');
  click('Refresh');
  await wait();
  http.expectOne(url).flush({
    ...source,
    quoteId: id,
    startDate: req.request.body.startDate,
    annualPremium: { amount: 500, currency: 'EUR' },
    status: 'OPEN',
    reviewStatus,
    manualReviewRequired: reviewStatus === 'PENDING',
    projectedAggregateVersion: 2,
  });
  detect();
  expect(root.textContent).toContain(
    reviewStatus === 'PENDING' ? 'Pending review' : 'Ready to issue',
  );
  expect(root.textContent.includes('Issue policy')).toBe(issue);
  expect(root.textContent.includes('Go to risk assessment')).toBe(risk);
  click('New quotation');
  expect(root.querySelector('[name=businessName]')).toBeTruthy();
  http.verify();
});

it.each([true, false])('prefills only with read access (%s)', async (allowed) => {
  const { http, input, detect, coverage } = await render(allowed ? ['QUOTE_READ'] : [], id);
  if (allowed) {
    http.expectOne(path + '/' + id).flush(source);
    detect();
  }
  expect(input('businessName').value).toBe(allowed ? 'Studio' : '');
  coverage();
  expect(input('insuredValue').value).toBe(allowed ? '€10,000' : '');
  http.verify();
});

it('stops automatic reads after the deadline and never resubmits', async () => {
  const { review, submit, root, http, detect } = await render(['QUOTE_READ']);
  review();
  const req = submit();
  vi.useFakeTimers();
  try {
    req.flush({ quoteId: id, aggregateVersion: 1 });
    vi.advanceTimersByTime(0);
    const read = http.expectOne(path + '/' + id);
    vi.advanceTimersByTime(11000);
    expect(read.cancelled).toBe(true);
    detect();
    expect(root.textContent).toContain('Saved — synchronizing');
    expect(root.textContent).toContain(id);
    http.verify();
  } finally {
    vi.useRealTimers();
  }
});

it.each([
  ['INVALID_START_DATE', 'startDate', 'Choose a date'],
  ['INVALID_INSURED_VALUE', 'insuredValue', 'Between'],
  ['INVALID_CURRENCY', 'reason', 'Unsupported currency'],
  ['OTHER', 'reason', 'Unsupported currency'],
])('handles %s without an errors array', async (code, field, message) => {
  const { review, submit, detect, root } = await render();
  review();
  submit().flush(
    { status: 400, code, detail: 'Unsupported currency' },
    { status: 400, statusText: 'Bad Request' },
  );
  detect();
  expect(root.querySelector('[name="' + field + '"]')).toBeTruthy();
  expect(root.querySelector('[role=alert]')?.textContent).toContain(message);
});

it('renders the initial heading and resets the live summary and draft', async () => {
  const { root, type, input, click, page } = await render();
  expect(root.querySelector('h1')?.textContent).toContain('New quotation');
  const summary = () => root.querySelector('aside')?.textContent;
  expect(summary()).toContain('Not completed');
  type('businessName', 'River');
  expect(summary()).toContain('River');
  click('Reset');
  expect(summary()).toContain('Not completed');
  expect(input('businessName').value).toBe('');
  expect(page.canLeave()).toBe(true);
});

it('compares server results and applies the selected value independently of the suggestion', async () => {
  const { coverage, type, input, click, http, detect, root, submit } = await render();
  coverage();
  type('insuredValue', '500000');
  type('startDate', input('startDate').min);
  click('Continue');
  const request = http.expectOne(path + '/simulations');
  expect(request.request.headers.has('Idempotency-Key')).toBe(false);
  expect(request.request.body.insuredValues.slice(0, 3)).toEqual([400000, 500000, 600000]);
  expect(request.request.body.insuredValues).toHaveLength(15);
  request.flush({
    currency: 'EUR',
    minimumInsuredValue: 10000,
    maximumInsuredValue: 2000000,
    riskLoadingThreshold: 500000,
    riskLoadingFactor: 1.1,
    options: [400000, 500000, 600000].map((insuredValue, i) => ({
      insuredValue,
      annualPremium: [800, 901, 1200][i],
      basePremium: 800,
      riskLoading: 0,
      minimumPremiumAdjustment: 0,
      manualReviewRequired: i === 2,
    })),
  });
  detect();
  type('budget', '1000');
  type('minimum', '400000');
  expect(root.textContent).toContain('Suggested option B');
  expect(root.querySelector('svg[role=img]')).toBeTruthy();
  expect(root.textContent).toContain('901');
  type('minimum', '600000');
  expect(root.textContent).toContain('No option meets');
  input('option').click();
  detect();
  click('Continue to review');
  expect(root.textContent).toContain('400,000');
  type('reason', 'Request');
  expect(submit().request.body.insuredValue).toBe(400000);
});

it('cancels stale simulations, retries errors and skips without changing coverage', async () => {
  const { coverage, type, input, click, http, detect, root, submit } = await render();
  coverage();
  type('insuredValue', '455555');
  type('startDate', input('startDate').min);
  click('Continue');
  const pending = http.expectOne(path + '/simulations');
  type('optionA', '250000');
  expect(pending.cancelled).toBe(true);
  click('Recalculate');
  const updated = http.expectOne(path + '/simulations');
  expect(updated.request.body.insuredValues[0]).toBe(250000);
  updated.flush({}, { status: 503, statusText: 'Unavailable' });
  detect();
  expect(root.querySelector('[role=alert]')).toBeTruthy();
  click('Retry');
  const retry = http.expectOne(path + '/simulations');
  click('Skip simulation');
  expect(retry.cancelled).toBe(true);
  type('reason', 'Request');
  expect(submit().request.body.insuredValue).toBe(455555);
});

it('switches to COP, proposes NIT and simulates clamped amounts', async () => {
  const { coverage, input, type, click, http, detect, next } = await render();
  coverage();
  type('insuredValue', '10000');
  type('startDate', input('startDate').min);
  const currency = input('currency');
  currency.value = 'COP';
  currency.dispatchEvent(new Event('change'));
  detect();
  expect(input('insuredValue').value).toContain('38,000,000');
  expect(input('insuredValue').max).toBe('7500000000');
  // Only the length of the number is checked, so changing the type keeps it valid
  expect(input('businessIdNumber')).toBeNull();
  expect(next().disabled).toBe(false);
  click('Continue');
  const simulation = http.expectOne(path + '/simulations');
  expect(simulation.request.body.currency).toBe('COP');
  expect(
    simulation.request.body.insuredValues.every((n: number) => n >= 38000000 && n <= 7500000000),
  ).toBe(true);
  click('Skip simulation');
  type('reason', 'New customer');
  next().click();
  expect(http.expectOne(path).request.body).toMatchObject({
    currency: 'COP',
    businessIdType: 'NIT',
    businessIdNumber: 'ES1234',
  });
});

it('preserves a manually chosen identification type across market changes', async () => {
  const { input, type, click, detect, next } = await render();
  type('businessName', 'Studio');
  const id = input('businessIdType');
  id.value = 'OTHER';
  id.dispatchEvent(new Event('change'));
  detect();
  type('businessIdNumber', 'x'.repeat(21));
  input('businessType').click();
  detect();
  expect(next().disabled).toBe(true);
  type('businessIdNumber', ' X 123 ');
  input('businessType').click();
  detect();
  click('Continue');
  const currency = input('currency');
  currency.value = 'COP';
  currency.dispatchEvent(new Event('change'));
  detect();
  click('Back');
  expect(input('businessIdType').value).toBe('OTHER');
});
