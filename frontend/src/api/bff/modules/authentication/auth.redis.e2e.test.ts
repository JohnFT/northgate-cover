import { RedisContainer, type StartedRedisContainer } from '@testcontainers/redis';
import { createClient } from 'redis';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';

import { hashKey } from '../../shared/utils/encryption';
import { Browser } from '../../testing/browser';
import { startBffServer, type RunningBff } from '../../testing/bff-server';
import { FakeBackend } from '../../testing/fake-backend';
import { testConfig } from '../../testing/test-config';

/**
 * Several BFF instances sharing Redis (ADR 0005). Uses a throwaway Redis
 * container (Testcontainers), never the developer's Redis.
 */
describe('BFF with Redis sessions', () => {
  let redis: StartedRedisContainer;
  let backend: FakeBackend;
  let instanceA: RunningBff;
  let instanceB: RunningBff;

  beforeAll(async () => {
    redis = await new RedisContainer('redis:8-alpine').start();
  }, 120_000);

  afterAll(async () => {
    await redis?.stop();
  });

  beforeEach(async () => {
    backend = new FakeBackend();
    await backend.start();
    const config = testConfig(backend.url, { redisUrl: redis.getConnectionUrl() });
    instanceA = await startBffServer(config);
    instanceB = await startBffServer(config);
  });

  afterEach(async () => {
    await instanceA.close();
    await instanceB.close();
    await backend.stop();
  });

  /** The same browser (cookies) talking to another instance, as behind a load balancer. */
  function sameBrowserOn(instance: RunningBff, browser: Browser): Browser {
    const other = new Browser(instance.baseUrl);
    browser.cookies.forEach((value, name) => other.cookies.set(name, value));
    return other;
  }

  it('shares sessions between instances', async () => {
    const onA = new Browser(instanceA.baseUrl);
    await onA.login();

    const onB = sameBrowserOn(instanceB, onA);
    const session = await onB.request('GET', '/api/auth/session');

    expect(session.status).toBe(200);
    expect((await session.json()).user.username).toBe('admin');
  });

  it('refreshes once across instances, so reuse detection never ends the session', async () => {
    backend.accessTokenTtlMs = 30_000; // inside the refresh margin: every request needs a refresh
    const onA = new Browser(instanceA.baseUrl);
    await onA.login();
    backend.accessTokenTtlMs = 15 * 60_000;
    backend.refreshDelayMs = 200; // both instances must see the expiring token at the same time
    const onB = sameBrowserOn(instanceB, onA);

    const responses = await Promise.all([
      ...Array.from({ length: 5 }, () => onA.request('GET', '/api/auth/session')),
      ...Array.from({ length: 5 }, () => onB.request('GET', '/api/auth/session')),
    ]);

    expect(responses.map((r) => r.status)).toEqual(Array(10).fill(200));
    expect(backend.count('/api/auth/refresh')).toBe(1);
  });

  it('stores sessions encrypted, under a hashed key, expiring with the session', async () => {
    const browser = new Browser(instanceA.baseUrl);
    await browser.login();
    const sessionId = browser.cookies.get('ng_session')!;

    const client = createClient({ url: redis.getConnectionUrl() });
    await client.connect();
    try {
      const key = `bff:session:${hashKey(sessionId)}`;
      const value = await client.get(key);
      expect(value).not.toBeNull();
      expect((await client.keys('bff:session:*')).every((k) => !k.includes(sessionId))).toBe(true);
      expect(value).not.toContain('eyJ');
      expect(value).not.toContain('refresh-');
      expect(value).not.toContain('Ada Admin');
      expect(await client.pTTL(key)).toBeGreaterThan(0);

      // A tampered value is rejected and removed.
      await client.set(key, 'tampered');
      expect((await browser.request('GET', '/api/auth/session')).status).toBe(401);
      expect(await client.exists(key)).toBe(0);
    } finally {
      await client.close();
    }
  });

  it('answers 503 SESSION_STORE_UNAVAILABLE when Redis is down', async () => {
    const down = await startBffServer(testConfig(backend.url, { redisUrl: 'redis://127.0.0.1:1' }));
    try {
      const response = await new Browser(down.baseUrl).login();
      expect(response.status).toBe(503);
      expect((await response.json()).code).toBe('SESSION_STORE_UNAVAILABLE');
    } finally {
      await down.close();
    }
  });
});
