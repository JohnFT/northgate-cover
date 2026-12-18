import { randomUUID } from 'node:crypto';
import { setTimeout as sleep } from 'node:timers/promises';

import { createClient } from 'redis';

import { hashKey } from '../shared/encryption';
import { BffError } from '../shared/errors';

export type RedisClient = ReturnType<typeof createClient>;

/**
 * One shared Redis connection, opened on first use. Commands fail fast while
 * Redis is down (no offline queue), so requests get 503 instead of hanging.
 */
export class RedisConnection {
  private readonly client: RedisClient;
  private connecting?: Promise<RedisClient>;
  private lastErrorLog = 0;

  constructor(url: string) {
    let connectedOnce = false;
    this.client = createClient({
      url,
      disableOfflineQueue: true,
      socket: {
        connectTimeout: 5_000,
        // A first connection that fails is reported at once (503); an established
        // connection that drops reconnects with backoff while commands fail fast.
        reconnectStrategy: (retries, cause) =>
          connectedOnce ? Math.min(retries * 100, 3_000) : cause,
      },
    });
    this.client.on('ready', () => (connectedOnce = true));
    this.client.on('error', (error: unknown) => {
      // Reconnection is automatic; log at most every 30 s.
      if (Date.now() - this.lastErrorLog > 30_000) {
        this.lastErrorLog = Date.now();
        console.error('[bff] Redis connection error', error);
      }
    });
  }

  /** The connected client. Any Redis failure becomes 503 SESSION_STORE_UNAVAILABLE. */
  async run<T>(command: (client: RedisClient) => Promise<T>): Promise<T> {
    try {
      this.connecting ??= this.client.connect();
      await this.connecting;
      return await command(this.client);
    } catch (error) {
      if (!this.client.isOpen) {
        this.connecting = undefined;
      }
      throw BffError.sessionStoreUnavailable(error);
    }
  }

  async close(): Promise<void> {
    if (this.client.isOpen) {
      await this.client.close();
    }
  }
}

export type Release = () => Promise<void>;

/** Mutual exclusion on a key, across every BFF instance that shares the lock store. */
export interface DistributedLock {
  /** Waits for the lock (up to waitMs, else 503) and returns its release function. */
  acquire(key: string): Promise<Release>;
}

export interface LockTimings {
  /** The lock expires on its own after this time if its holder dies. */
  readonly ttlMs: number;
  readonly waitMs: number;
  readonly pollMs: number;
}

/** One instance: a lock per key in this process. */
export class InMemoryLock implements DistributedLock {
  private readonly tails = new Map<string, Promise<void>>();

  async acquire(key: string): Promise<Release> {
    const previous = this.tails.get(key) ?? Promise.resolve();
    let release!: () => void;
    const current = new Promise<void>((resolve) => (release = resolve));
    const tail = previous.then(() => current);
    this.tails.set(key, tail);
    await previous;
    return async () => {
      release();
      if (this.tails.get(key) === tail) {
        this.tails.delete(key);
      }
    };
  }
}

/** Deletes the lock only if this holder still owns it. */
const RELEASE_SCRIPT = `
if redis.call('get', KEYS[1]) == ARGV[1] then
  return redis.call('del', KEYS[1])
end
return 0`;

/** Several instances: SET NX PX with an owner token; released with a compare-and-delete script. */
export class RedisLock implements DistributedLock {
  constructor(
    private readonly redis: RedisConnection,
    private readonly timings: LockTimings,
  ) {}

  async acquire(key: string): Promise<Release> {
    const redisKey = `bff:lock:${hashKey(key)}`;
    const owner = randomUUID();
    const deadline = Date.now() + this.timings.waitMs;

    for (;;) {
      const acquired = await this.redis.run((client) =>
        client.set(redisKey, owner, {
          condition: 'NX',
          expiration: { type: 'PX', value: this.timings.ttlMs },
        }),
      );
      if (acquired === 'OK') {
        return async () => {
          await this.redis
            .run((client) => client.eval(RELEASE_SCRIPT, { keys: [redisKey], arguments: [owner] }))
            .catch(() => undefined); // it expires on its own
        };
      }
      if (Date.now() >= deadline) {
        throw BffError.sessionStoreUnavailable(`Timed out waiting for lock ${key}`);
      }
      await sleep(this.timings.pollMs);
    }
  }
}

/** Redis when configured (several instances), otherwise memory (one local instance). */
export function createLock(redis: RedisConnection | null, timings: LockTimings): DistributedLock {
  return redis ? new RedisLock(redis, timings) : new InMemoryLock();
}
