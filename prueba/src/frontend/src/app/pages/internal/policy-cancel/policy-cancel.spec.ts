import {
  ALL,
  details,
  ID,
  open,
  scheduled,
  simulate,
  submit,
  type,
} from '../policy/policy.testing';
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
