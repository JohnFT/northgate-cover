import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { startBffServer, type RunningBff } from '../testing/bff-server';
import { Browser } from '../testing/browser';
import { FakeBackend } from '../testing/fake-backend';
import { testConfig } from '../testing/test-config';

/** The app sends X-API-Version; the BFF calls the backend's /api/{version}/... */
describe('BFF API version', () => {
  let backend: FakeBackend;
  let bff: RunningBff;

  beforeEach(async () => {
    backend = new FakeBackend();
    backend.permissions = ['QUOTE_CREATE'];
    await backend.start();
    bff = await startBffServer(testConfig(backend.url));
  });

  afterEach(async () => {
    await bff.close();
    await backend.stop();
  });

  it('calls the versioned backend API, v1 with or without the header', async () => {
    const browser = new Browser(bff.baseUrl);
    expect((await browser.login()).status).toBe(200);
    expect((await browser.request('GET', '/api/quotes/markets')).status).toBe(200);
    const response = await browser.request('GET', '/api/quotes/markets', undefined, {
      'X-API-Version': 'v1',
    });
    expect(response.status).toBe(200);
    expect(backend.calls).toContain('/api/quotes/markets');
    expect(backend.unversionedCalls).toEqual([]);
  });

  it('refuses a version it does not serve', async () => {
    const browser = new Browser(bff.baseUrl);
    expect((await browser.login()).status).toBe(200);
    const response = await browser.request('GET', '/api/quotes/markets', undefined, {
      'X-API-Version': 'v9',
    });
    expect(response.status).toBe(400);
    expect((await response.json()).code).toBe('VALIDATION_ERROR');
  });
});
