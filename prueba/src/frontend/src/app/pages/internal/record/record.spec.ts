import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import type { QuoteView } from '@shared/contracts/quote.contract';
import { routes } from '../../../app.routes';
import { AuthService } from '../../../core/auth/auth.service';
import { provideTestContent, settle } from '../../../core/content/content.testing';

const ID = '655f7f74-19ab-459b-889e-72cdbb189538';
const today = new Date().toISOString().slice(0, 10);
const quote = (over: Partial<QuoteView> = {}): QuoteView => ({
  quoteId: ID,
  businessName: 'Blue River Restaurant',
  businessIdType: 'NIT',
  businessIdNumber: '900123456-8',
  businessType: 'RESTAURANT',
  insuredValue: { amount: 600000, currency: 'EUR' },
  annualPremium: { amount: 2244, currency: 'EUR' },
  status: 'OPEN',
  reviewStatus: 'PENDING',
  manualReviewRequired: true,
  startDate: today,
  createdAt: today + 'T10:00:00Z',
  expiresAt: '2999-01-01T00:00:00Z',
  reviewedAt: null,
  reviewedByName: null,
  createdByName: null,
  reviewReason: null,
  issuedAt: null,
  policyId: null,
  marketId: 'EXERCISE_EUR',
  marketVersion: 1,
  projectedAggregateVersion: 1,
  projectedAt: today + 'T10:00:00Z',
  evaluatedAt: today + 'T10:00:00Z',
  ...over,
});

async function open(permissions: string[], value: QuoteView) {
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
  const harness = await RouterTestingHarness.create('/quotes/' + ID);
  await settle(harness);
  http.expectOne('/api/quotes/' + ID).flush(value);
  harness.detectChanges();
  return { http, harness, page: harness.routeNativeElement! };
}

const buttons = (page: HTMLElement) =>
  [...page.querySelectorAll<HTMLButtonElement>('form button')].map((b) => b.textContent!.trim());

it('shows the quote and lets a risk analyst approve it with a reason', async () => {
  const { http, harness, page } = await open(
    ['QUOTE_READ', 'QUOTE_APPROVE', 'QUOTE_REJECT'],
    quote(),
  );
  expect(page.querySelector('h1')?.textContent).toContain('Blue River Restaurant');
  expect(page.textContent).toContain('NIT 900123456-8');
  expect(page.textContent).toContain('Manual review required');
  expect(buttons(page)).toEqual(['Approve', 'Reject']);
  const reason = page.querySelector<HTMLTextAreaElement>('textarea[name=reason]')!;
  reason.value = 'Within appetite';
  reason.dispatchEvent(new Event('input'));
  harness.detectChanges();
  await harness.fixture.whenStable();
  harness.detectChanges();
  page.querySelector<HTMLButtonElement>('form button')!.click();
  const post = http.expectOne('/api/quotes/' + ID + '/approve');
  expect(post.request.body).toEqual({ reason: 'Within appetite' });
  expect(post.request.headers.get('Idempotency-Key')).toBeTruthy();
});

it('offers no decision without permissions and issue only when ready', async () => {
  const pending = await open(['QUOTE_READ'], quote());
  expect(buttons(pending.page)).toEqual([]);
  TestBed.resetTestingModule();
  const ready = await open(
    ['QUOTE_READ', 'POLICY_ISSUE', 'QUOTE_APPROVE'],
    quote({ reviewStatus: 'NOT_REQUIRED', manualReviewRequired: false }),
  );
  expect(buttons(ready.page)).toEqual(['Issue policy']);
  expect(ready.page.textContent).toContain('Ready to issue');
});

it('shows who reviewed the quote and the review message', async () => {
  const { page } = await open(
    ['QUOTE_READ'],
    quote({
      reviewStatus: 'APPROVED',
      reviewedAt: today + 'T12:00:00Z',
      createdByName: 'Luis Pérez',
      reviewedByName: 'Ana García',
      reviewReason: 'Aprobada con inspección',
    }),
  );
  expect(page.textContent).toContain('Reviewed by');
  expect(page.textContent).toContain('Ana García');
  expect(page.textContent).toContain('Created by');
  expect(page.textContent).toContain('Luis Pérez');
  expect(page.textContent).toContain('Aprobada con inspección');
});
