import type { RedisConnection } from '../../core/redis';
import { Encryption, hashKey } from '../../shared/encryption';
import type { CurrentUser } from '@shared/contracts/session.contract';

/** A signed-in browser, as the BFF keeps it. Never sent to the browser. */
export interface Session {
  readonly id: string;
  readonly user: CurrentUser;
  readonly accessToken: string;
  readonly accessTokenExpiresAt: number;
  /** Value of the backend's northgate_refresh cookie. */
  readonly refreshToken: string;
  readonly expiresAt: number;
}

export interface SessionRepository {
  findById(id: string): Promise<Session | null>;
  save(session: Session): Promise<void>;
  delete(id: string): Promise<void>;
}

/**
 * One local instance only: sessions are lost on restart. For several
 * instances, a Redis repository (encrypted at rest) replaces it (ADR 0005).
 */
export class InMemorySessionRepository implements SessionRepository {
  private readonly sessions = new Map<string, Session>();

  async findById(id: string): Promise<Session | null> {
    const session = this.sessions.get(id);
    if (!session || session.expiresAt <= Date.now()) {
      this.sessions.delete(id);
      return null;
    }
    return session;
  }

  async save(session: Session): Promise<void> {
    this.removeExpired();
    this.sessions.set(session.id, session);
  }

  async delete(id: string): Promise<void> {
    this.sessions.delete(id);
  }

  private removeExpired(): void {
    const now = Date.now();
    for (const [id, session] of this.sessions) {
      if (session.expiresAt <= now) {
        this.sessions.delete(id);
      }
    }
  }
}

/**
 * Sessions shared by every BFF instance. Each value is encrypted (AES-GCM,
 * bound to its session id), keyed by a hash of the id, and expires with the
 * backend session.
 */
export class RedisSessionRepository implements SessionRepository {
  constructor(
    private readonly redis: RedisConnection,
    private readonly encryption: Encryption,
  ) {}

  async findById(id: string): Promise<Session | null> {
    const sealed = await this.redis.run((client) => client.get(keyOf(id)));
    if (!sealed) {
      return null;
    }
    const json = this.encryption.open(sealed, id);
    const session = json ? (JSON.parse(json) as Session) : null;
    if (!session || session.expiresAt <= Date.now()) {
      await this.delete(id);
      return null;
    }
    return session;
  }

  async save(session: Session): Promise<void> {
    const ttlMs = Math.floor(session.expiresAt - Date.now());
    if (ttlMs <= 0) {
      await this.delete(session.id);
      return;
    }
    const sealed = this.encryption.seal(JSON.stringify(session), session.id);
    await this.redis.run((client) =>
      client.set(keyOf(session.id), sealed, { expiration: { type: 'PX', value: ttlMs } }),
    );
  }

  async delete(id: string): Promise<void> {
    await this.redis.run((client) => client.del(keyOf(id)));
  }
}

function keyOf(sessionId: string): string {
  return `bff:session:${hashKey(sessionId)}`;
}

/** Redis when configured (several instances), otherwise memory (one local instance). */
export function createSessionRepository(
  redis: RedisConnection | null,
  secret: Buffer,
): SessionRepository {
  return redis
    ? new RedisSessionRepository(redis, new Encryption(secret))
    : new InMemorySessionRepository();
}
