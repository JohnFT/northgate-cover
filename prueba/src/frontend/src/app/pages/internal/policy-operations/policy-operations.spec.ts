import { Location } from '@angular/common';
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
import { routes } from '../../../app.routes';
import { AuthService } from '../../../core/auth/auth.service';
import { provideTestContent, settle } from '../../../core/content/content.testing';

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

async function open(
  permissions: string[],
  value: PolicyDetails,
  ledger = [movement()],
  route = '',
  state?: object,
) {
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
  const harness = await RouterTestingHarness.create('/policies/' + ID + route);
  await settle(harness);
  if (state) TestBed.inject(Location).replaceState('/policies/' + ID + route, '', state);
  http.expectOne('/api/policies/' + ID).flush(value);
  harness.detectChanges();
  await harness.fixture.whenStable();
  if (value.latestCancellation?.status === 'SCHEDULED') {
    http
      .expectOne((r) => r.url === MOVEMENTS && r.params.get('size') === '100')
      .flush({
        content: [movement({ type: 'CANCELLATION', cancellationId: 'c1', amount: eur(-324.55) })],
        totalPages: 1,
      });
  }
  if (!route || route.startsWith('/movements/') || route.startsWith('/endorsements/'))
    http
      .expectOne((r) => r.url === MOVEMENTS)
      .flush({ content: ledger, page: 0, size: 10, totalElements: ledger.length, totalPages: 1 });
  harness.detectChanges();
  return { http, harness, page: harness.routeNativeElement! };
}

async function simulate(http: HttpTestingController, harness: RouterTestingHarness, path: string) {
  await new Promise((resolve) => setTimeout(resolve, 350));
  const preview = http.expectOne('/api/policies/' + ID + '/' + path + '/simulation');
  expect(preview.request.headers.has('Idempotency-Key')).toBe(false);
  expect(preview.request.body.reason).toBeUndefined();
  preview.flush({
    currency: 'EUR',
    termDays: 365,
    remainingDays: 123,
    termEnd: '2026-12-31',
    ...(path === 'cancel'
      ? { annualPremium: 680, refund: 937.75 }
      : {
          businessType: 'RESTAURANT',
          ratePerMille: 3.4,
          minimumPremium: 150,
          riskLoadingThreshold: 500000,
          riskLoadingFactor: 1.1,
          annualPremiumDifference: 170,
          currentBreakdown: {
            insuredValue: 200000,
            basePremium: 680,
            riskLoading: 0,
            riskLoadingApplied: false,
            minimumPremiumAdjustment: 0,
            annualPremium: 680,
          },
          newBreakdown: {
            insuredValue: 250000,
            basePremium: 850,
            riskLoading: 0,
            riskLoadingApplied: false,
            minimumPremiumAdjustment: 0,
            annualPremium: 850,
          },
          currentInsuredValue: 200000,
          currentAnnualPremium: 680,
          newAnnualPremium: 850,
          financialImpact: 127.4,
        }),
  });
  harness.detectChanges();
  expect(harness.routeNativeElement!.textContent).toContain('123 days');
  expect(harness.routeNativeElement!.textContent).toContain('How it is calculated');
  expect(harness.routeNativeElement!.textContent).toContain('365 days');
  expect(harness.routeNativeElement!.textContent).toContain(
    path === 'cancel' ? '937.75' : '127.40',
  );
}

async function type(
  harness: RouterTestingHarness,
  page: HTMLElement,
  values: Record<string, string>,
) {
  for (const [name, value] of Object.entries(values)) {
    if (name === 'reason') {
      const select = page.querySelector<HTMLSelectElement>('select[name=reason]')!;
      select.value = 'Other';
      select.dispatchEvent(new Event('change'));
      harness.detectChanges();
    }
    const field = page.querySelector<HTMLInputElement>(
      `[name=${name === 'reason' ? 'customReason' : name}]`,
    )!;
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
  const { page } = await open(['POLICY_READ'], details(), [
    movement(),
    movement({ movementId: 'm2', type: 'CANCELLATION', amount: eur(-340.5) }),
  ]);
  expect(page.textContent).toContain('Blue River Restaurant');
  expect(page.textContent).toContain('EXERCISE_EUR v1');
  expect(page.querySelector('a[href$="/endorse"]')).toBeNull();
  const table = page.querySelector('[data-testid=policy-movements]')!;
  expect(table.textContent).toContain('Premium movements');
  expect(table.textContent).toContain('Cancellation refund');
  expect(table.textContent).toMatch(/-€?340\.50|−€?340\.50|-340\.50/);
  // Read-only users see no change form.
  expect(page.querySelector('[data-testid=policy-operations]')).toBeNull();
});

it('endorses an active policy with an idempotency key', async () => {
  const { http, harness, page } = await open(ALL, details(), [], '/endorse');

  const date = page.querySelector<HTMLInputElement>('[name=effectiveDate]')!;
  expect(date.min).toBe('2026-03-01');
  expect(date.max).toBe('2026-12-31');
  await type(harness, page, {
    insuredValue: '250000',
    effectiveDate: '2026-04-01',
    reason: 'More stock',
  });
  await simulate(http, harness, 'endorsements');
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
    financialImpact: 126.4,
    currency: 'EUR',
    aggregateVersion: 2,
  });
  harness.detectChanges();
  expect(page.textContent).toContain('Endorsement created');
  for (const part of ['126.40', 'More stock', '680.00', '850.00', 'Updating the policy'])
    expect(page.textContent).toContain(part);
  expect(page.textContent).not.toContain('Back to policy');
  await new Promise((resolve) => setTimeout(resolve, 10));
  http.expectOne('/api/policies/' + ID).flush(details({ projectedAggregateVersion: 2 }));
  harness.detectChanges();
  expect(page.textContent).toContain('Back to policy');
  expect(page.textContent).toContain('View endorsement');
});

it('shows the backend reason when a command is refused', async () => {
  const { http, harness, page } = await open(ALL, details(), [], '/endorse');
  await type(harness, page, {
    insuredValue: '200000',
    effectiveDate: '2026-04-01',
    reason: 'Same value',
  });
  await simulate(http, harness, 'endorsements');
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
  const { http, harness, page } = await open(ALL, details(), [], '/cancel');

  harness.detectChanges();
  expect(page.querySelector('[name=insuredValue]')).toBeNull();
  const select = page.querySelector('select[name=reason]') as HTMLSelectElement;
  select.selectedIndex = 1;
  select.dispatchEvent(new Event('change'));
  await type(harness, page, { effectiveDate: '2026-06-30', notes: 'Closing' });
  await simulate(http, harness, 'cancel');
  expect(page.textContent).toContain('937.75');
  submit(page);
  const post = http.expectOne('/api/policies/' + ID + '/cancel');
  expect(post.request.body).toEqual({
    effectiveDate: '2026-06-30',
    reason: 'Client request — Closing',
  });
  post.flush({
    effectiveDate: scheduled.effectiveDate,
    refund: 937.76,
    currency: 'EUR',
    aggregateVersion: 2,
  });
  harness.detectChanges();
  expect(page.textContent).toContain('937.76');
  await new Promise((resolve) => setTimeout(resolve, 10));
  http
    .expectOne('/api/policies/' + ID)
    .flush(details({ projectedAggregateVersion: 2, status: 'CANCELLATION_SCHEDULED' }, scheduled));
  harness.detectChanges();
  expect(page.querySelector('a[href*="withdraw"]')?.textContent).toContain('Withdraw cancellation');
});

it('offers withdrawal while a cancellation is scheduled', async () => {
  const { http, harness, page } = await open(
    ALL,
    details(
      { status: 'CANCELLATION_SCHEDULED', scheduledCancellationDate: '2026-06-30' },
      scheduled,
    ),
    [],
    '/withdraw',
  );
  await type(harness, page, { reason: 'Customer stays' });
  submit(page);
  http.expectNone('/api/policies/' + ID + '/cancellation/withdraw');
  harness.detectChanges();
  expect(page.querySelector('form')?.textContent).toContain('324.55');
  expect(page.textContent).toContain('I confirm withdrawal');
  page.querySelector<HTMLInputElement>('[type=checkbox]')!.click();
  harness.detectChanges();
  submit(page);
  const post = http.expectOne('/api/policies/' + ID + '/cancellation/withdraw');
  expect(post.request.body).toEqual({ reason: 'Customer stays' });
  post.flush({
    policyId: ID,
    cancellationEffectiveDate: scheduled.effectiveDate,
    reversalAmount: 324.55,
    currency: 'EUR',
    aggregateVersion: 3,
  });
  await new Promise((resolve) => setTimeout(resolve, 10));
  http.expectOne('/api/policies/' + ID).flush(details({ projectedAggregateVersion: 3 }));
  harness.detectChanges();
  expect(page.textContent).toContain('Coverage remains active');
  expect(page.textContent).toContain('View movements');
  expect(page.textContent).toContain('Recorded as compensating movement');
});

it('hides commands outside the active term', async () => {
  const { page } = await open(ALL, details({ status: 'EXPIRED' }));
  expect(page.querySelector('a[href$="/cancel"]')).toBeNull();
  expect(page.querySelector('[data-testid=policy-operations] form')).toBeNull();
});

it('cancels stale simulations and blocks confirmation on a preview error', async () => {
  const { http, harness, page } = await open(ALL, details(), [], '/endorse');
  const path = '/api/policies/' + ID + '/endorsements/simulation';
  await type(harness, page, { insuredValue: '230000', effectiveDate: '2026-05-01' });
  await new Promise((resolve) => setTimeout(resolve, 350));
  const stale = http.expectOne(path);
  await type(harness, page, { insuredValue: '200000' });
  expect(stale.cancelled).toBe(true);
  await new Promise((resolve) => setTimeout(resolve, 350));
  const preview = http.expectOne(path);
  expect(preview.request.body).toEqual({ insuredValue: 200000, effectiveDate: '2026-05-01' });
  preview.flush({ code: 'INSURED_VALUE_UNCHANGED' }, { status: 400, statusText: 'Bad Request' });
  harness.detectChanges();
  expect(page.querySelector('[role=alert]')?.textContent).toContain('must differ');
  expect(page.querySelector<HTMLButtonElement>('[type=submit]')?.disabled).toBe(true);
  page.querySelector<HTMLButtonElement>('[role=alert] button')!.click();
  await simulate(http, harness, 'endorsements');
  expect(page.querySelector<HTMLButtonElement>('[type=submit]')?.disabled).toBe(false);
  http.verify();
});

it('explains a zero adjustment when both annual premiums reach the minimum', async () => {
  const { http, harness, page } = await open(ALL, details(), [], '/endorse');
  await type(harness, page, { insuredValue: '60000', effectiveDate: '2026-04-01' });
  await new Promise((resolve) => setTimeout(resolve, 350));
  http.expectOne('/api/policies/' + ID + '/endorsements/simulation').flush({
    businessType: 'RETAIL_SHOP',
    ratePerMille: 2.1,
    minimumPremium: 150,
    riskLoadingThreshold: 500000,
    riskLoadingFactor: 1.1,
    annualPremiumDifference: 0,
    currentBreakdown: {
      insuredValue: 45000,
      basePremium: 94.5,
      riskLoading: 0,
      riskLoadingApplied: false,
      minimumPremiumAdjustment: 55.5,
      annualPremium: 150,
    },
    newBreakdown: {
      insuredValue: 60000,
      basePremium: 126,
      riskLoading: 0,
      riskLoadingApplied: false,
      minimumPremiumAdjustment: 24,
      annualPremium: 150,
    },

    currency: 'EUR',
    effectiveDate: '2026-04-01',
    termStart: '2026-02-19',
    termEnd: '2027-02-18',
    termDays: 365,
    remainingDays: 324,
    currentInsuredValue: 45000,
    newInsuredValue: 60000,
    currentAnnualPremium: 150,
    newAnnualPremium: 150,
    financialImpact: 0,
  });
  harness.detectChanges();
  for (const fragment of [
    'Both premiums',
    '94.50',
    '126.00',
    '55.50',
    '24.00',
    '2.10 ‰',
    'Remaining term:',
    '= 324 days',
    'Policy term:',
    '= 365 days',
    '× 324 / 365 =',
  ])
    expect(page.textContent).toContain(fragment);
});

it('expands a reversal and compares endorsement versions', async () => {
  const d = details();
  const { page, harness } = await open(
    ALL,
    {
      ...d,
      versions: [
        ...d.versions,
        {
          ...d.versions[0],
          versionNumber: 2,
          previousVersionNumber: 1,
          insuredValue: eur(250000),
          annualPremium: eur(850),
          reason: 'More stock',
        },
      ],
    },
    [movement({ type: 'CANCELLATION_REVERSAL', relatedMovementId: 'original' })],
  );
  expect(page.querySelector('tbody a')?.getAttribute('href')).toContain('/movements/m1');
  Array.from(page.querySelectorAll('button'))
    .find((b) => b.textContent.trim() === 'Endorsements')!
    .click();
  harness.detectChanges();
  expect(page.textContent).toMatch(/200,000.00\s*→\s*€250,000.00/);
  expect(page.textContent).toMatch(/680.00\s*→\s*€850.00/);
  expect(page.textContent).toContain('More stock');
});

it('shows the backend rejection if the cancellation takes effect during review', async () => {
  const { http, harness, page } = await open(
    ALL,
    details(
      { status: 'CANCELLATION_SCHEDULED', scheduledCancellationDate: scheduled.effectiveDate },
      scheduled,
    ),
    [],
    '/withdraw',
  );
  await type(harness, page, { reason: 'Keep coverage' });
  page.querySelector<HTMLInputElement>('[type=checkbox]')!.click();
  harness.detectChanges();
  submit(page);
  http
    .expectOne('/api/policies/' + ID + '/cancellation/withdraw')
    .flush({ code: 'CANCELLATION_ALREADY_EFFECTIVE' }, { status: 409, statusText: 'Conflict' });
  harness.detectChanges();
  expect(page.querySelector('[role=alert]')?.textContent).toContain(
    'The cancellation has already taken effect.',
  );
});

it('links scheduled cancellations to withdrawal', async () => {
  const { page } = await open(
    ALL,
    details(
      { status: 'CANCELLATION_SCHEDULED', scheduledCancellationDate: scheduled.effectiveDate },
      scheduled,
    ),
  );
  expect(page.querySelector('a[href$="/withdraw"]')).toBeTruthy();
  expect(page.textContent).toContain('324.55');
  expect(page.textContent).toContain('Property Cover');
});
it('shows the immutable movement and formatted reference', async () => {
  const { page } = await open(
    ['POLICY_READ'],
    details(),
    [
      movement({
        movementId: 'abcd1234-more',
        type: 'CANCELLATION_REVERSAL',
        relatedMovementId: 'original',
      }),
    ],
    '/movements/abcd1234-more',
  );
  for (const part of [
    'original',
    'abcd1234-more',
    'u1',
    'MOV-ABCD1234',
    'Immutable ledger',
    '+€680.00',
  ])
    expect(page.textContent).toContain(part);
});
it('matches historical endorsements by version without inventing days', async () => {
  sessionStorage.removeItem('endorsement-period:' + ID + ':2');
  const d = details();
  const { page } = await open(
    ['POLICY_READ'],
    {
      ...d,
      versions: [
        ...d.versions,
        { ...d.versions[0], versionNumber: 2, previousVersionNumber: 1, annualPremium: eur(850) },
      ],
    },
    [movement(), movement({ type: 'ENDORSEMENT', policyVersionNumber: 2, amount: eur(126.4) })],
    '/endorsements/2',
  );
  for (const part of ['680.00', '850.00', '+€126.40', 'Applied'])
    expect(page.textContent).toContain(part);
  expect(page.textContent).not.toContain('Remaining days');
});

it('clears a custom withdrawal reason when a preset is selected', async () => {
  const { page, harness, http } = await open(
    ALL,
    details(
      { status: 'CANCELLATION_SCHEDULED', scheduledCancellationDate: scheduled.effectiveDate },
      scheduled,
    ),
    [],
    '/withdraw',
  );
  await type(harness, page, { reason: 'Custom' });
  const select = page.querySelector<HTMLSelectElement>('select[name=reason]')!;
  select.value = 'Scheduled by mistake';
  select.dispatchEvent(new Event('change'));
  page.querySelector<HTMLInputElement>('[type=checkbox]')!.click();
  harness.detectChanges();
  expect(page.querySelector('[name=customReason]')).toBeNull();
  submit(page);
  expect(http.expectOne('/api/policies/' + ID + '/cancellation/withdraw').request.body.reason).toBe(
    'Scheduled by mistake',
  );
});

it('restores an accepted withdrawal on reload without posting again', async () => {
  const { page, http, harness } = await open(
    ALL,
    details({ projectedAggregateVersion: 3 }),
    [],
    '/withdraw',
    {
      receipt: {
        reason: 'Client request',
        comparison: null,
        result: {
          policyId: ID,
          cancellationEffectiveDate: scheduled.effectiveDate,
          reversalAmount: 324.55,
          currency: 'EUR',
          aggregateVersion: 3,
        },
      },
    },
  );
  harness.detectChanges();
  expect(page.textContent).toContain('Cancellation withdrawn');
  expect(page.textContent).toContain('View movements');
  expect(page.querySelector('form')).toBeNull();
  http.verify();
});
