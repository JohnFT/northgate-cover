import { randomUUID } from 'node:crypto';

import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { startBffServer, type RunningBff } from '../../testing/bff-server';
import { Browser } from '../../testing/browser';
import { FakeBackend } from '../../testing/fake-backend';
import { testConfig } from '../../testing/test-config';

const newVersion = {
  marketId: 'EXERCISE_EUR',
  currency: 'EUR',
  minimumInsuredValue: 10000,
  maximumInsuredValue: 2000000,
  minimumPremium: 175,
  riskLoadingThreshold: 500000,
  riskLoadingFactor: 1.1,
  manualReviewThreshold: 500000,
  rates: { OFFICE: 1.3, RETAIL_SHOP: 2.1, RESTAURANT: 3.4, WORKSHOP: 4.5 },
};

describe('BFF markets (/api/markets)', () => {
  let backend: FakeBackend;
  let bff: RunningBff;

  beforeEach(async () => {
    backend = new FakeBackend();
    backend.permissions = ['MARKET_MANAGE'];
    backend.addMarketVersion({}, true);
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

  it('requires a session and MARKET_MANAGE on every endpoint', async () => {
    expect((await new Browser(bff.baseUrl).request('GET', '/api/markets')).status).toBe(401);

    backend.permissions = ['QUOTE_CREATE'];
    const agent = await signedIn();
    expect((await agent.request('GET', '/api/markets')).status).toBe(403);
    expect((await agent.request('POST', '/api/markets/versions', newVersion)).status).toBe(403);
    expect((await agent.request('DELETE', `/api/markets/periods/${randomUUID()}`)).status).toBe(
      403,
    );
    expect(backend.requests).toHaveLength(0);
  });

  it('lists versions and periods with the documented fields only', async () => {
    const browser = await signedIn();

    const overview = await browser.request('GET', '/api/markets');
    const text = await overview.text();
    const body = JSON.parse(text);
    expect(body.versions).toHaveLength(1);
    expect(body.versions[0]).toMatchObject({ marketId: 'EXERCISE_EUR', version: 1 });
    expect(body.periods[0]).toMatchObject({ currency: 'EUR', status: 'ACTIVE', validTo: null });
    expect(text).not.toContain('internalNote');
  });

  it('creates a version and replaces the period in force; overlaps are a 409', async () => {
    const browser = await signedIn();

    expect(
      (await browser.request('POST', '/api/markets/versions', { ...newVersion, marketId: 'eur' }))
        .status,
    ).toBe(400);
    const created = await browser.request('POST', '/api/markets/versions', newVersion);
    expect(created.status).toBe(201);
    expect(await created.json()).toMatchObject({ marketId: 'EXERCISE_EUR', version: 2 });

    const overlap = await browser.request('POST', '/api/markets/periods', {
      marketId: 'EXERCISE_EUR',
      version: 2,
    });
    expect(overlap.status).toBe(409);
    expect((await overlap.json()).code).toBe('MARKET_ACTIVATION_OVERLAP');

    expect(
      (
        await browser.request('POST', '/api/markets/periods', {
          marketId: 'EXERCISE_EUR',
          version: 2,
          validFrom: 'tomorrow',
        })
      ).status,
    ).toBe(400);

    const validFrom = new Date(Date.now() + 86_400_000).toISOString();
    const scheduled = await browser.request('POST', '/api/markets/periods', {
      marketId: 'EXERCISE_EUR',
      version: 2,
      validFrom,
      replace: true,
    });
    expect(scheduled.status).toBe(201);
    const period = await scheduled.json();
    expect(period).toMatchObject({ version: 2, status: 'SCHEDULED', validFrom });

    const cancelled = await browser.request(
      'DELETE',
      `/api/markets/periods/${period.activationId}`,
    );
    expect(cancelled.status).toBe(204);
    expect(backend.requests.at(-1)).toMatchObject({
      method: 'DELETE',
      path: `/api/markets/periods/${period.activationId}`,
    });
  });

  it('ends a period now or at a date and validates the id', async () => {
    const [active] = [...backend.marketPeriods.values()];
    const browser = await signedIn();

    expect((await browser.request('POST', '/api/markets/periods/nope/end', {})).status).toBe(400);
    const ended = await browser.request(
      'POST',
      `/api/markets/periods/${active['activationId']}/end`,
      {},
    );
    expect(ended.status).toBe(200);
    expect(await ended.json()).toMatchObject({ status: 'ENDED' });
  });
});
