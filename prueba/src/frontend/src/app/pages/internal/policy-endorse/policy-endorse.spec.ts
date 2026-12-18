import { ALL, details, ID, open, simulate, submit, type } from '../policy/policy.testing';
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
