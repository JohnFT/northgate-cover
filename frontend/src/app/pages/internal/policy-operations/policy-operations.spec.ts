import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import type {
  PolicyCancellation,
  PolicyDetails,
  PolicySummary,
  PremiumMovement,
} from '@shared/contracts/policy.contract';
import { routes } from '../../app.routes';
import { AuthService } from '../../core/auth/auth.service';
import { provideTestContent, settle } from '../../core/content/content.testing';

const ID = '7d1f2c3a-5b6e-4f70-8a9b-0c1d2e3f4a5b';
const MOVEMENTS = '/api/policies/' + ID + '/movements';
const ALL = ['POLICY_READ', 'POLICY_ENDORSE', 'POLICY_CANCEL', 'POLICY_WITHDRAW_CANCELLATION'];
const eur = (amount: number) => ({ amount, currency: 'EUR' });

const summary = (over: Partial<PolicySummary> = {}): PolicySummary => ({
  policyId: ID,
  policyNumber: 'POL-2026-000001',
  quoteId: '655f7f74-19ab-459b-889e-72cdbb189538',
  businessName: 'Blue River Restaurant',
  businessType: 'RESTAURANT',
  status: 'ACTIVE',
  asOf: '2026-03-01',
  coverageStartDate: '2026-01-01',
  coverageEndDate: '2026-12-31',
  currency: 'EUR',
  currentInsuredValue: eur(200000),
  currentAnnualPremium: eur(680),
  currentVersionNumber: 1,
  latestVersionNumber: 1,
  netPremium: eur(680),
  scheduledCancellationDate: null,
  issuedAt: '2026-01-01T09:00:00Z',
  projectedAggregateVersion: 1,
  projectedAt: '2026-01-01T09:00:01Z',
  ...over,
});

const details = (
  over: Partial<PolicySummary> = {},
  latestCancellation: PolicyCancellation | null = null,
): PolicyDetails => ({
  summary: summary(over),
  versions: [
    {
      versionNumber: 1,
      previousVersionNumber: null,
      effectiveDate: '2026-01-01',
      insuredValue: eur(200000),
      annualPremium: eur(680),
      reason: 'Issued',
      aggregateVersion: 1,
      createdAt: '2026-01-01T09:00:00Z',
      createdBy: 'u1',
    },
  ],
  latestCancellation,
  issueReason: 'Issued',
  issuedBy: 'u1',
  marketId: 'EXERCISE_EUR',
  marketVersion: 1,
});

const movement = (over: Partial<PremiumMovement> = {}): PremiumMovement => ({
  movementId: 'm1',
  type: 'ISSUE',
  amount: eur(680),
  effectiveDate: '2026-01-01',
  policyVersionNumber: 1,
  cancellationId: null,
  relatedMovementId: null,
  reason: 'Issued',
  aggregateVersion: 1,
  createdAt: '2026-01-01T09:00:00Z',
  performedBy: 'u1',
  ...over,
});

const scheduled: PolicyCancellation = {
  cancellationId: 'c1',
  status: 'SCHEDULED',
  effectiveDate: '2026-06-30',
  reason: 'Closing',
  requestedAt: '2026-03-01T10:00:00Z',
  requestedBy: 'u1',
  withdrawnAt: null,
  withdrawnBy: null,
  withdrawalReason: null,
};

async function open(permissions: string[], value: PolicyDetails, ledger = [movement()]) {
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter(routes),
      provideTestContent(),
      {
        provide: AuthService,
        useValue: {
          user: () => ({ fullName: 'Test', roles: [] }),
          isAuthenticated: () => true,
          passwordChangeRequired: () => false,
          hasPermission: (p: string) => permissions.includes(p),
        },
      },
    ],
  });
  const http = TestBed.inject(HttpTestingController);
  const harness = await RouterTestingHarness.create('/policies/' + ID);
  await settle(harness);
  http.expectOne('/api/policies/' + ID).flush(value);
  harness.detectChanges();
  await harness.fixture.whenStable();
  http
    .expectOne((r) => r.url === MOVEMENTS)
    .flush({ content: ledger, page: 0, size: 10, totalElements: ledger.length, totalPages: 1 });
  harness.detectChanges();
  return { http, harness, page: harness.routeNativeElement! };
}

const tabs = (page: HTMLElement) =>
  [...page.querySelectorAll<HTMLButtonElement>('[role=group] button')].map((b) =>
    b.textContent!.trim(),
  );

async function type(
  harness: RouterTestingHarness,
  page: HTMLElement,
  values: Record<string, string>,
) {
  for (const [name, value] of Object.entries(values)) {
    const field = page.querySelector<HTMLInputElement>(`[name=${name}]`)!;
    field.value = value;
    field.dispatchEvent(new Event('input'));
  }
  harness.detectChanges();
  await harness.fixture.whenStable();
  harness.detectChanges();
}

const submit = (page: HTMLElement) =>
  page.querySelector<HTMLButtonElement>('[data-testid=policy-operations] [type=submit]')!.click();

it('shows the premium ledger with signed amounts', async () => {
  const { page } = await open(
    ['POLICY_READ'],
    details(),
    [movement(), movement({ movementId: 'm2', type: 'CANCELLATION', amount: eur(-340.5) })],
  );
  const table = page.querySelector('[data-testid=policy-movements]')!;
  expect(table.textContent).toContain('Premium movements');
  expect(table.textContent).toContain('Cancellation refund');
  expect(table.textContent).toMatch(/-€?340\.50|−€?340\.50|-340\.50/);
  // Read-only users see no change form.
  expect(page.querySelector('[data-testid=policy-operations]')).toBeNull();
});

it('endorses an active policy with an idempotency key', async () => {
  const { http, harness, page } = await open(ALL, details());
  expect(tabs(page)).toEqual(['Endorse', 'Cancel']);
  const date = page.querySelector<HTMLInputElement>('[name=effectiveDate]')!;
  expect(date.min).toBe('2026-03-01');
  expect(date.max).toBe('2026-12-31');
  await type(harness, page, {
    insuredValue: '250000',
    effectiveDate: '2026-04-01',
    reason: 'More stock',
  });
  submit(page);
  const post = http.expectOne('/api/policies/' + ID + '/endorsements');
  expect(post.request.body).toEqual({
    insuredValue: 250000,
    effectiveDate: '2026-04-01',
    reason: 'More stock',
  });
  expect(post.request.headers.get('Idempotency-Key')).toBeTruthy();
  post.flush({
    policyId: ID,
    policyVersionNumber: 2,
    effectiveDate: '2026-04-01',
    annualPremium: 850,
    financialImpact: 127.4,
    currency: 'EUR',
    aggregateVersion: 2,
  });
  harness.detectChanges();
  expect(page.textContent).toContain('Endorsement recorded (version 2).');
  expect(page.textContent).toContain('+');
});

it('shows the backend reason when a command is refused', async () => {
  const { http, harness, page } = await open(ALL, details());
  await type(harness, page, {
    insuredValue: '200000',
    effectiveDate: '2026-04-01',
    reason: 'Same value',
  });
  submit(page);
  http
    .expectOne('/api/policies/' + ID + '/endorsements')
    .flush(
      { code: 'INSURED_VALUE_UNCHANGED', status: 400 },
      { status: 400, statusText: 'Bad Request' },
    );
  harness.detectChanges();
  expect(page.querySelector('[role=alert]')?.textContent).toContain(
    'The new insured value must differ from the current one.',
  );
});

it('schedules a cancellation', async () => {
  const { http, harness, page } = await open(ALL, details());
  page.querySelectorAll<HTMLButtonElement>('[role=group] button')[1].click();
  harness.detectChanges();
  expect(page.querySelector('[name=insuredValue]')).toBeNull();
  await type(harness, page, { effectiveDate: '2026-06-30', reason: 'Closing' });
  submit(page);
  const post = http.expectOne('/api/policies/' + ID + '/cancel');
  expect(post.request.body).toEqual({ effectiveDate: '2026-06-30', reason: 'Closing' });
});

it('offers withdrawal while a cancellation is scheduled', async () => {
  const { http, harness, page } = await open(
    ALL,
    details(
      { status: 'CANCELLATION_SCHEDULED', scheduledCancellationDate: '2026-06-30' },
      scheduled,
    ),
  );
  expect(tabs(page)).toEqual(['Endorse', 'Withdraw cancellation']);
  expect(page.textContent).toContain('Cancellation scheduled for');
  page.querySelectorAll<HTMLButtonElement>('[role=group] button')[1].click();
  harness.detectChanges();
  await type(harness, page, { reason: 'Customer stays' });
  submit(page);
  const post = http.expectOne('/api/policies/' + ID + '/cancellation/withdraw');
  expect(post.request.body).toEqual({ reason: 'Customer stays' });
});

it('explains that a policy not in force cannot be changed', async () => {
  const { page } = await open(ALL, details({ status: 'EXPIRED' }));
  expect(page.textContent).toContain('The policy is not in force today');
  expect(page.querySelector('[data-testid=policy-operations] form')).toBeNull();
});
