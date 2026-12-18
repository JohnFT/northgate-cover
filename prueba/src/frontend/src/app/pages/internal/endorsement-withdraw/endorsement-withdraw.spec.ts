import type { PolicyDetails, PolicyVersion } from '@shared/contracts/policy.contract';
import { ALL, details, eur, ID, open, submit, type } from '../policy/policy.testing';

const v2: PolicyVersion = {
  versionNumber: 2,
  previousVersionNumber: 1,
  effectiveDate: '2026-04-01',
  insuredValue: eur(250000),
  annualPremium: eur(850),
  reason: 'Extension',
  aggregateVersion: 2,
  createdAt: '2026-03-01T09:00:00Z',
  createdBy: 'u1',
};
/** A policy (as of 2026-03-01) with version 2 scheduled for 2026-04-01. */
const withPending = (version: Partial<PolicyVersion> = {}): PolicyDetails => {
  const value = details({ latestVersionNumber: 2, projectedAggregateVersion: 2 });
  return { ...value, versions: [...value.versions, { ...v2, ...version }] };
};
const WITHDRAW = '/api/policies/' + ID + '/endorsements/2/withdraw';

it('withdraws the pending endorsement with a reason and a confirmation', async () => {
  const { http, harness, page } = await open(ALL, withPending(), [], '/endorsements/2/withdraw');
  expect(page.textContent).toContain('Version 2');
  await type(harness, page, { reason: 'Client changed their mind' });
  submit(page);
  http.expectNone(WITHDRAW);
  page.querySelector<HTMLInputElement>('[type=checkbox]')!.click();
  harness.detectChanges();
  submit(page);
  const post = http.expectOne(WITHDRAW);
  expect(post.request.body).toEqual({ reason: 'Client changed their mind' });
  expect(post.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/);
  post.flush({
    policyId: ID,
    versionNumber: 2,
    aggregateVersion: 3,
    endorsementEffectiveDate: '2026-04-01',
    status: 'ACTIVE',
    reversalAmount: -127.4,
    financialImpact: -127.4,
    currency: 'EUR',
  });
  harness.detectChanges();
  expect(page.textContent).toContain('Version 2 is withdrawn');
  expect(page.textContent).toContain('-€127.40');
  await new Promise((resolve) => setTimeout(resolve, 10));
  http
    .expectOne('/api/policies/' + ID)
    .flush(withPending({ withdrawnAt: '2026-03-01T10:00:00Z', withdrawalReason: 'Mistake' }));
});

it('shows the backend rejection when the endorsement is no longer pending', async () => {
  const { http, harness, page } = await open(ALL, withPending(), [], '/endorsements/2/withdraw');
  await type(harness, page, { reason: 'Mistake' });
  page.querySelector<HTMLInputElement>('[type=checkbox]')!.click();
  harness.detectChanges();
  submit(page);
  http
    .expectOne(WITHDRAW)
    .flush({ code: 'ENDORSEMENT_NOT_PENDING' }, { status: 409, statusText: 'Conflict' });
  harness.detectChanges();
  expect(page.querySelector('[role=alert]')?.textContent).toContain('no longer pending');
});

it('offers no form for a version that is not pending', async () => {
  const { page } = await open(
    ALL,
    withPending({ withdrawnAt: '2026-03-01T10:00:00Z', withdrawalReason: 'Mistake' }),
    [],
    '/endorsements/2/withdraw',
  );
  expect(page.querySelector('form')).toBeNull();
  expect(page.querySelector('[role=alert]')?.textContent).toContain('no longer pending');
});

it('blocks a new endorsement while one is pending and links to withdraw it', async () => {
  const { page } = await open(ALL, withPending(), [], '/endorse');
  expect(page.querySelector('form')).toBeNull();
  expect(page.querySelector('[data-testid=pending-endorsement]')?.textContent).toContain(
    'version 2',
  );
  const links = [...page.querySelectorAll('a')].map((a) => a.getAttribute('href'));
  expect(links).toContain('/policies/' + ID + '/endorsements/2/withdraw');
});
