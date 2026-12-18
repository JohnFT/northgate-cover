import type { BackendName } from '@shared/contracts/session.contract';
import { randomBytes } from 'node:crypto';

import type { DistributedLock, LockTimings } from '../../core/redis';
import { BffError } from '../../shared/errors';
import type { ChangePasswordRequest } from '@shared/contracts/session.contract';
import type { AuthRepository, IssuedTokens } from '../repositories/auth.repository';
import type { Session, SessionRepository } from '../repositories/session.repository';

/** The refresh lock outlives one refresh (csrf + refresh + me, 10 s timeout each). */
export const REFRESH_LOCK: LockTimings = { ttlMs: 35_000, waitMs: 35_000, pollMs: 50 };

/** Login, logout and keeping the backend access token fresh (ADR 0005). */
export class AuthService {
  /** Refreshes in progress in this instance, by session id. */
  private readonly refreshing = new Map<string, Promise<Session | null>>();

  constructor(
    private readonly northgate: AuthRepository,
    private readonly sessions: SessionRepository,
    private readonly locks: DistributedLock,
    private readonly refreshMarginMs: number,
  ) {}

  async login(
    username: string,
    password: string,
    correlationId: string,
    backend?: BackendName,
  ): Promise<Session> {
    const tokens = await this.northgate.login(
      username,
      password,
      correlationId,
      this.northgate.backendFor(backend),
    );
    const session = await this.toSession(
      randomBytes(32).toString('base64url'),
      tokens,
      correlationId,
    );
    await this.sessions.save(session);
    return session;
  }

  async logout(sessionId: string, correlationId: string): Promise<void> {
    const session = await this.sessions.findById(sessionId);
    if (!session) {
      return;
    }
    await this.sessions.delete(sessionId);
    await this.northgate.logout(session.refreshToken, correlationId, session.user.backend).catch((error) => {
      // The BFF session is gone either way; the backend one expires on its own.
      console.warn(`[bff] backend logout failed (correlationId=${correlationId})`, error);
    });
  }

  /**
   * The backend revokes every session of the user on success, this one
   * included, so the BFF session ends too (no backend logout: its refresh
   * token is already revoked). On failure the session is kept.
   */
  async changePassword(
    session: Session,
    request: ChangePasswordRequest,
    correlationId: string,
  ): Promise<void> {
    await this.northgate.changePassword(session.accessToken, request, correlationId, session.user.backend);
    await this.sessions.delete(session.id);
  }

  /** The session with a usable access token, or null when it no longer exists. */
  async getActiveSession(sessionId: string, correlationId: string): Promise<Session | null> {
    const session = await this.sessions.findById(sessionId);
    if (!session) {
      return null;
    }
    return this.isFresh(session) ? session : this.refreshOnce(session.id, correlationId);
  }

  private isFresh(session: Session): boolean {
    return session.accessTokenExpiresAt - this.refreshMarginMs > Date.now();
  }

  /**
   * Exactly one refresh per session, across requests and instances. Two
   * refreshes with the same refresh token would look like token theft, and
   * the backend would revoke the session.
   */
  private refreshOnce(sessionId: string, correlationId: string): Promise<Session | null> {
    let refresh = this.refreshing.get(sessionId);
    if (!refresh) {
      refresh = this.refreshUnderLock(sessionId, correlationId).finally(() =>
        this.refreshing.delete(sessionId),
      );
      this.refreshing.set(sessionId, refresh);
    }
    return refresh;
  }

  private async refreshUnderLock(
    sessionId: string,
    correlationId: string,
  ): Promise<Session | null> {
    const release = await this.locks.acquire(`refresh:${sessionId}`);
    try {
      // Re-read under the lock: another instance may have refreshed already.
      const current = await this.sessions.findById(sessionId);
      if (!current || this.isFresh(current)) {
        return current;
      }
      return await this.refresh(current, correlationId);
    } finally {
      await release();
    }
  }

  private async refresh(session: Session, correlationId: string): Promise<Session | null> {
    try {
      const tokens = await this.northgate.refresh(session.refreshToken, correlationId, session.user.backend);
      const refreshed = await this.toSession(session.id, tokens, correlationId);
      await this.sessions.save(refreshed);
      return refreshed;
    } catch (error) {
      if (error instanceof BffError && error.status < 500) {
        // Expired, revoked or reused: the backend ended the session.
        await this.sessions.delete(session.id);
        return null;
      }
      throw error;
    }
  }

  /** Permissions are re-read on every login and refresh, so role changes reach the UI. */
  private async toSession(
    id: string,
    tokens: IssuedTokens,
    correlationId: string,
  ): Promise<Session> {
    const user = await this.northgate.getCurrentUser(tokens.accessToken, correlationId, tokens.backend);
    return {
      id,
      user,
      accessToken: tokens.accessToken,
      accessTokenExpiresAt: tokens.accessTokenExpiresAt,
      refreshToken: tokens.refreshToken,
      expiresAt: tokens.sessionExpiresAt,
    };
  }
}
