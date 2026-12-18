import { Location } from '@angular/common';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import type {
  PolicyCancellation,
  PolicyDetails,
  PolicySummary,
  PremiumMovement,
} from '@shared/contracts/policy.contract';
import { expect } from 'vitest';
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
  if (
    !route ||
    route.startsWith('/movements/') ||
    (route.startsWith('/endorsements/') && !route.endsWith('/withdraw'))
  )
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

export {
  ALL,
  details,
  eur,
  ID,
  movement,
  MOVEMENTS,
  open,
  scheduled,
  simulate,
  submit,
  summary,
  type,
};
