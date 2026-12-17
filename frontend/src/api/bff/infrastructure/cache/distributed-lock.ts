import { randomUUID } from 'node:crypto';
import { setTimeout as sleep } from 'node:timers/promises';

import { BffError } from '../../shared/errors/bff-error';
import { hashKey } from '../../shared/utils/encryption';
import { RedisConnection } from './redis.client';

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
        client.set(redisKey, owner, { condition: 'NX', expiration: { type: 'PX', value: this.timings.ttlMs } }),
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
