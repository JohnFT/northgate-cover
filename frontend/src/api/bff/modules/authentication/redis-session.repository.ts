import { RedisConnection } from '../../infrastructure/cache/redis.client';
import { Encryption, hashKey } from '../../shared/utils/encryption';
import { Session } from './auth.models';
import { SessionRepository } from './session.repository';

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
