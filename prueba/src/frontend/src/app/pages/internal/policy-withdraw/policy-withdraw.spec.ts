import { ALL, details, ID, open, scheduled, submit, type } from '../policy/policy.testing';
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
