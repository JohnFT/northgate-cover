import { createClient } from 'redis';

import { BffError } from '../../shared/errors/bff-error';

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
        reconnectStrategy: (retries, cause) => (connectedOnce ? Math.min(retries * 100, 3_000) : cause),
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
