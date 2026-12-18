import { ALL, details, eur, movement, open, scheduled } from '../policy/policy.testing';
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

it('hides commands outside the active term', async () => {
  const { page } = await open(ALL, details({ status: 'EXPIRED' }));
  expect(page.querySelector('a[href$="/cancel"]')).toBeNull();
  expect(page.querySelector('[data-testid=policy-operations] form')).toBeNull();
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
