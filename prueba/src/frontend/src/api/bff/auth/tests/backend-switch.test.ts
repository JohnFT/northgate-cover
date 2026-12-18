import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { startBffServer, type RunningBff } from '../../testing/bff-server';
import { Browser } from '../../testing/browser';
import { FakeBackend } from '../../testing/fake-backend';
import { testConfig } from '../../testing/test-config';

/** The sign-in picks the backend; every call of that session goes there, on /api/v1. */
describe('BFF backend switch', () => {
  let current: FakeBackend;
  let simple: FakeBackend;
  let bff: RunningBff;

  beforeEach(async () => {
    current = new FakeBackend();
    simple = new FakeBackend();
    current.permissions = simple.permissions = ['QUOTE_READ', 'QUOTE_CREATE'];
    await current.start();
    await simple.start();
    bff = await startBffServer(testConfig(current.url, { simpleBackendUrl: simple.url }));
  });

  afterEach(async () => {
    await bff.close();
    await current.stop();
    await simple.stop();
  });

  async function login(backend?: string): Promise<{ browser: Browser; body: { user: { backend: string } } }> {
    const browser = new Browser(bff.baseUrl);
    await browser.csrf();
    const response = await browser.request('POST', '/api/auth/login', {
      username: 'admin',
      password: 'correct-password',
      ...(backend ? { backend } : {}),
    });
    expect(response.status).toBe(200);
    return { browser, body: await response.json() };
  }

  it('uses the default backend when none is chosen', async () => {
    const { browser, body } = await login();
    expect(body.user.backend).toBe('current');
    expect((await browser.request('GET', '/api/quotes/markets')).status).toBe(200);
    expect(current.calls).toContain('/api/quotes/markets');
    expect(simple.calls).toEqual([]);
  });

  it('sends every call of a simple session to the simple backend, versioned', async () => {
    const { browser, body } = await login('simple');
    expect(body.user.backend).toBe('simple');
    expect((await browser.request('GET', '/api/quotes/markets')).status).toBe(200);
    expect((await browser.request('POST', '/api/auth/logout')).status).toBe(204);

    expect(simple.calls).toEqual(
      expect.arrayContaining(['/api/auth/csrf', '/api/auth/login', '/api/auth/me', '/api/quotes/markets']),
    );
    expect(simple.calls).toContain('/api/auth/logout');
    expect(current.calls).toEqual([]);
    expect(simple.unversionedCalls).toEqual([]);
  });

  it('refuses a backend that is not configured', async () => {
    await bff.close();
    bff = await startBffServer(testConfig(current.url));
    const browser = new Browser(bff.baseUrl);
    await browser.csrf();
    const response = await browser.request('POST', '/api/auth/login', {
      username: 'admin',
      password: 'correct-password',
      backend: 'simple',
    });
    expect(response.status).toBe(503);
  });
});
