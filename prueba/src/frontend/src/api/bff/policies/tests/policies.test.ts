import { randomUUID } from 'node:crypto';

import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { startBffServer, type RunningBff } from '../../testing/bff-server';
import { Browser } from '../../testing/browser';
import { FakeBackend } from '../../testing/fake-backend';
import { testConfig } from '../../testing/test-config';

const ALL_PERMISSIONS = [
  'POLICY_READ',
  'POLICY_ENDORSE',
  'POLICY_CANCEL',
  'POLICY_WITHDRAW_CANCELLATION',
];

describe('BFF policies (/api/policies)', () => {
  let backend: FakeBackend;
  let bff: RunningBff;

  beforeEach(async () => {
    backend = new FakeBackend();
    backend.permissions = ALL_PERMISSIONS;
    await backend.start();
    bff = await startBffServer(testConfig(backend.url));
  });

  afterEach(async () => {
    await bff.close();
    await backend.stop();
  });

  async function signedIn(): Promise<Browser> {
    const browser = new Browser(bff.baseUrl);
    expect((await browser.login()).status).toBe(200);
    return browser;
  }

  it('simulates endorsements without a key', async () => {
    const browser = await signedIn();
    const id = idOf(backend.addPolicy());
    const path = `/api/policies/${id}/endorsements/simulation`;
    expect((await browser.request('POST', path, {})).status).toBe(400);
    const result = await browser.request('POST', path, {
      effectiveDate: '2027-09-01',
      insuredValue: 60000,
    });
    expect(result.status).toBe(200);
    expect(await result.json()).toMatchObject({
      policyId: id,
      remainingDays: 122,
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
      financialImpact: 0,
    });
    expect(backend.requests.at(-1)?.headers.idempotencyKey).toBeUndefined();
  });
  it('simulates cancel without a key', async () => {
    const browser = await signedIn();
    const id = idOf(backend.addPolicy());
    const path = `/api/policies/${id}/cancel/simulation`;
    expect((await browser.request('POST', path, {})).status).toBe(400);
    const result = await browser.request('POST', path, {
      effectiveDate: '2027-09-01',
    });
    expect(result.status).toBe(200);
    expect(await result.json()).toMatchObject({
      policyId: id,
      remainingDays: 122,
      refund: 937.75,
    });
    expect(backend.requests.at(-1)?.headers.idempotencyKey).toBeUndefined();
  });
  function command(
    browser: Browser,
    path: string,
    body: unknown,
    key: string = randomUUID(),
  ): Promise<Response> {
    return browser.request('POST', path, body, { 'Idempotency-Key': key });
  }

  function idOf(policy: Record<string, unknown>): string {
    return (policy['summary'] as Record<string, unknown>)['policyId'] as string;
  }

  it('requires a session, and the permission, before calling the backend', async () => {
    expect((await new Browser(bff.baseUrl).request('GET', '/api/policies')).status).toBe(401);

    backend.permissions = ['POLICY_READ'];
    const reader = await signedIn();
    const policy = backend.addPolicy();
    const denied = await command(reader, `/api/policies/${idOf(policy)}/cancel`, {
      effectiveDate: '2027-09-01',
      reason: 'Customer request',
    });

    expect(denied.status).toBe(403);
    expect((await denied.json()).code).toBe('ACCESS_DENIED');
    expect(backend.requests).toHaveLength(0);
  });

  it('searches with the validated query and the session token, and returns only documented fields', async () => {
    backend.addPolicy();
    backend.addPolicy({ status: 'CANCELLED' });
    const browser = await signedIn();

    const response = await browser.request(
      'GET',
      '/api/policies?status=ACTIVE&asOf=2027-03-15&ignored=x',
    );
    const text = await response.text();

    expect(response.status).toBe(200);
    const page = JSON.parse(text);
    expect(page.content).toHaveLength(1);
    expect(page.content[0].netPremium).toEqual({ amount: 1875.5, currency: 'EUR' });
    expect(text).not.toContain('internalNote');

    const [sent] = backend.requests;
    expect(sent.path).toBe('/api/policies?status=ACTIVE&asOf=2027-03-15');
    expect(sent.headers.authorization).toMatch(/^Bearer eyJ/);
  });

  it('rejects an invalid query or policy id without calling the backend', async () => {
    const browser = await signedIn();

    expect((await browser.request('GET', '/api/policies?status=OPEN')).status).toBe(400);
    expect((await browser.request('GET', '/api/policies?asOf=2027-02-30')).status).toBe(400);
    expect((await browser.request('GET', '/api/policies?quoteId=nope')).status).toBe(400);
    expect((await browser.request('GET', '/api/policies/not-a-uuid')).status).toBe(400);
    expect(
      (await browser.request('GET', `/api/policies/${randomUUID()}/movements?size=0`)).status,
    ).toBe(400);
    expect(backend.requests).toHaveLength(0);
  });

  it('gets a policy with its versions and movements; the backend 404 passes through', async () => {
    const policy = backend.addPolicy();
    const browser = await signedIn();

    const found = await browser.request('GET', `/api/policies/${idOf(policy)}?asOf=2027-03-15`);
    const details = await found.json();
    expect(found.status).toBe(200);
    expect(details.summary.policyId).toBe(idOf(policy));
    expect(details.versions).toHaveLength(1);
    expect(details.latestCancellation).toBeNull();
    expect(details.summary.internalNote).toBeUndefined();
    expect(details.movements).toBeUndefined();

    const movements = await browser.request('GET', `/api/policies/${idOf(policy)}/movements`);
    expect((await movements.json()).content[0].type).toBe('ISSUE');

    const missing = await browser.request('GET', `/api/policies/${randomUUID()}`);
    expect(missing.status).toBe(404);
    expect((await missing.json()).code).toBe('POLICY_NOT_FOUND');
  });

  it('endorses: Idempotency-Key and body required, retries replayed, Location set', async () => {
    const policy = backend.addPolicy();
    const browser = await signedIn();
    const path = `/api/policies/${idOf(policy)}/endorsements`;
    const endorsement = { insuredValue: 300000, effectiveDate: '2027-06-01', reason: 'New oven' };

    expect((await browser.request('POST', path, endorsement)).status).toBe(400); // no key
    expect((await command(browser, path, { ...endorsement, insuredValue: -1 })).status).toBe(400);
    expect(backend.requests).toHaveLength(0);

    const key = randomUUID();
    const created = await command(browser, path, endorsement, key);
    const retried = await command(browser, path, endorsement, key);

    expect(created.status).toBe(201);
    expect(created.headers.get('Location')).toBe(`/api/policies/${idOf(policy)}`);
    expect(await retried.json()).toEqual(await created.json());
    expect(backend.requests.map((request) => request.headers.idempotencyKey)).toEqual([key, key]);
  });

  it('withdraws the pending endorsement; the version must be a positive integer', async () => {
    const policy = backend.addPolicy();
    const browser = await signedIn();
    const base = `/api/policies/${idOf(policy)}`;

    const notPending = await command(browser, `${base}/endorsements/1/withdraw`, { reason: 'x' });
    expect(notPending.status).toBe(409);
    expect((await notPending.json()).code).toBe('ENDORSEMENT_NOT_PENDING');

    await command(browser, `${base}/endorsements`, {
      insuredValue: 250000,
      effectiveDate: '2027-03-01',
      reason: 'Extension',
    });
    const withdraw = await command(browser, `${base}/endorsements/2/withdraw`, {
      reason: 'Entered by mistake',
    });
    expect(withdraw.status).toBe(200);
    expect(await withdraw.json()).toMatchObject({
      versionNumber: 2,
      reversalAmount: -250.12,
      currency: 'EUR',
    });

    expect(
      (await command(browser, `${base}/endorsements/0/withdraw`, { reason: 'x' })).status,
    ).toBe(400);
    expect(
      (await command(browser, `${base}/endorsements/abc/withdraw`, { reason: 'x' })).status,
    ).toBe(400);
    expect((await command(browser, `${base}/endorsements/2/withdraw`, {})).status).toBe(400);
  });

  it('schedules and withdraws a cancellation; backend conflicts pass through', async () => {
    const policy = backend.addPolicy();
    const browser = await signedIn();
    const base = `/api/policies/${idOf(policy)}`;

    const notScheduled = await command(browser, `${base}/cancellation/withdraw`, { reason: 'x' });
    expect(notScheduled.status).toBe(409);
    expect((await notScheduled.json()).code).toBe('CANCELLATION_NOT_SCHEDULED');

    const cancel = await command(browser, `${base}/cancel`, {
      effectiveDate: '2027-09-01',
      reason: 'Business closed',
    });
    const cancelled = await cancel.json();
    expect(cancel.status).toBe(200);
    expect(cancelled).toMatchObject({ status: 'SCHEDULED', refund: 937.75, currency: 'EUR' });

    const withdraw = await command(browser, `${base}/cancellation/withdraw`, {
      reason: 'Reopened',
    });
    expect(withdraw.status).toBe(200);
    expect(await withdraw.json()).toMatchObject({
      cancellationId: cancelled.cancellationId,
      status: 'WITHDRAWN',
      cancellationEffectiveDate: '2027-09-01',
    });

    expect((await command(browser, `${base}/cancel`, { reason: 'No date' })).status).toBe(400);
  });
});
