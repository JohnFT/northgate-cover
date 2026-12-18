import { details, eur, ID, movement, open } from '../policy/policy.testing';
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
