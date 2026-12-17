import { RedisContainer, type StartedRedisContainer } from '@testcontainers/redis';
import { setTimeout as sleep } from 'node:timers/promises';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';

import { InMemoryLock, RedisLock, type DistributedLock } from './distributed-lock';
import { RedisConnection } from './redis.client';

async function assertMutualExclusion(lock: DistributedLock): Promise<void> {
  const events: string[] = [];
  const worker = async (name: string) => {
    const release = await lock.acquire('refresh:session-1');
    events.push(`${name}:in`);
    await sleep(30);
    events.push(`${name}:out`);
    await release();
  };
  await Promise.all([worker('a'), worker('b'), worker('c')]);
  for (let i = 0; i < events.length; i += 2) {
    expect(events[i].split(':')[0]).toBe(events[i + 1].split(':')[0]); // never interleaved
  }
}

describe('InMemoryLock', () => {
  it('serializes holders of the same key', async () => {
    await assertMutualExclusion(new InMemoryLock());
  });
});

describe('RedisLock', () => {
  let redis: StartedRedisContainer;
  let connection: RedisConnection;

  beforeAll(async () => {
    redis = await new RedisContainer('redis:8-alpine').start();
    connection = new RedisConnection(redis.getConnectionUrl());
  }, 120_000);

  afterAll(async () => {
    await connection?.close();
    await redis?.stop();
  });

  it('serializes holders of the same key, across connections', async () => {
    await assertMutualExclusion(new RedisLock(connection, { ttlMs: 5_000, waitMs: 5_000, pollMs: 5 }));
  });

  it('expires when its holder dies, and an expired holder cannot release the new owner', async () => {
    const lock = new RedisLock(connection, { ttlMs: 100, waitMs: 2_000, pollMs: 10 });
    const deadHolder = await lock.acquire('refresh:session-2'); // never released in time
    const next = await lock.acquire('refresh:session-2'); // acquired after the TTL

    await deadHolder(); // must not delete the new owner's lock
    const third = new RedisLock(connection, { ttlMs: 1_000, waitMs: 50, pollMs: 10 });
    await expect(third.acquire('refresh:session-2')).rejects.toMatchObject({ code: 'SESSION_STORE_UNAVAILABLE' });
    await next();
  });
});
