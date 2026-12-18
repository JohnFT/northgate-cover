import { details, movement, open } from '../policy/policy.testing';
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
