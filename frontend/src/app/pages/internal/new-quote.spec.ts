import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, ActivatedRoute } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { provideTestContent, settle } from '../../core/content/content.testing';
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
    input('businessType').click();
    detect();
    click('Continue');
  };
  const review = () => {
    coverage();
    type('insuredValue', '10000');
    type('startDate', input('startDate').min);
    click('Continue');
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
  type('reason', 'note');
  click('Back');
  expect(input('insuredValue').value).toBe('2000000');
  click('Back');
  expect(input('businessName').value).toBe(' Studio ');
  click('Continue');
  click('Continue');
  expect(input('reason').value).toBe('note');
});

it('retries unknown outcomes with the same key and displays backend field errors', async () => {
  const { review, submit, root, type, detect } = await render();
  review();
  const first = submit();
  expect(first.request.method).toBe('POST');
  expect(first.request.body).toEqual({
    businessName: 'Studio',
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
  expect(input('insuredValue').value).toBe(allowed ? '10000' : '');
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
