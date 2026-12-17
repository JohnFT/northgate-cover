import express from 'express';
import type { Server } from 'node:http';
import type { AddressInfo } from 'node:net';
import { randomUUID } from 'node:crypto';

/**
 * Stand-in for the Spring backend's /api/auth endpoints with the rules the
 * BFF depends on: CSRF cookie + header on login, refresh and logout;
 * refresh-token rotation; reuse of a consumed refresh token revokes the
 * session.
 */
export class FakeBackend {
  accessTokenTtlMs = 15 * 60_000;
  /** Slows /api/auth/refresh down, so concurrent refreshes overlap. */
  refreshDelayMs = 0;
  readonly calls: string[] = [];

  private server?: Server;
  private readonly users = new Map([['admin', 'correct-password']]);
  /** refresh token → session id */
  private readonly liveRefreshTokens = new Map<string, string>();
  private readonly consumedRefreshTokens = new Map<string, string>();
  private readonly revokedSessions = new Set<string>();
  private readonly accessTokens = new Map<string, string>();

  get url(): string {
    return `http://127.0.0.1:${(this.server!.address() as AddressInfo).port}`;
  }

  liveRefreshTokenCount(): number {
    return this.liveRefreshTokens.size;
  }

  /** Simulates a backend-side revocation (password change, deactivation...). */
  revokeAllSessions(): void {
    for (const session of this.liveRefreshTokens.values()) {
      this.revokedSessions.add(session);
    }
  }

  count(path: string): number {
    return this.calls.filter((call) => call === path).length;
  }

  async start(): Promise<void> {
    const app = express();
    app.use(express.json());
    app.use((req, _res, next) => {
      this.calls.push(req.path);
      next();
    });

    app.get('/api/auth/csrf', (_req, res) => {
      res.append('Set-Cookie', `XSRF-TOKEN=${randomUUID()}; Path=/; SameSite=Strict`);
      res.status(204).end();
    });

    const csrfOk = (req: express.Request) => {
      const cookie = cookieOf(req, 'XSRF-TOKEN');
      return !!cookie && cookie === req.get('X-XSRF-TOKEN');
    };

    app.post('/api/auth/login', (req, res) => {
      if (!csrfOk(req)) {
        res.status(403).json({ code: 'ACCESS_DENIED' });
        return;
      }
      const { username, password } = req.body as { username: string; password: string };
      if (this.users.get(username) !== password) {
        res.status(401).type('application/problem+json').json({ status: 401, code: 'AUTHENTICATION_FAILED' });
        return;
      }
      this.issueTokens(res, randomUUID());
    });

    app.post('/api/auth/refresh', async (req, res) => {
      await new Promise((resolve) => setTimeout(resolve, this.refreshDelayMs));
      if (!csrfOk(req)) {
        res.status(403).json({ code: 'ACCESS_DENIED' });
        return;
      }
      const token = cookieOf(req, 'northgate_refresh') ?? '';
      const reusedSession = this.consumedRefreshTokens.get(token);
      if (reusedSession) {
        this.revokedSessions.add(reusedSession);
        res.status(401).json({ status: 401, code: 'AUTHENTICATION_FAILED' });
        return;
      }
      const session = this.liveRefreshTokens.get(token);
      if (!session || this.revokedSessions.has(session)) {
        res.status(401).json({ status: 401, code: 'AUTHENTICATION_FAILED' });
        return;
      }
      this.liveRefreshTokens.delete(token);
      this.consumedRefreshTokens.set(token, session);
      this.issueTokens(res, session);
    });

    app.post('/api/auth/logout', (req, res) => {
      if (!csrfOk(req)) {
        res.status(403).json({ code: 'ACCESS_DENIED' });
        return;
      }
      const session = this.liveRefreshTokens.get(cookieOf(req, 'northgate_refresh') ?? '');
      if (session) {
        this.revokedSessions.add(session);
        for (const [token, owner] of this.liveRefreshTokens) {
          if (owner === session) {
            this.liveRefreshTokens.delete(token);
          }
        }
      }
      res.append('Set-Cookie', 'northgate_refresh=; Path=/api/auth; Max-Age=0');
      res.status(204).end();
    });

    app.get('/api/auth/me', (req, res) => {
      const token = (req.get('Authorization') ?? '').replace(/^Bearer /, '');
      const session = this.accessTokens.get(token);
      if (!session || this.revokedSessions.has(session)) {
        res.status(401).json({ status: 401, code: 'AUTHENTICATION_FAILED' });
        return;
      }
      res.json({
        userId: '11111111-1111-4111-8111-111111111111',
        username: 'admin',
        firstName: 'Ada',
        lastName: 'Admin',
        fullName: 'Ada Admin',
        roles: ['ADMIN'],
        permissions: ['QUOTE_READ', 'QUOTE_APPROVE'],
      });
    });

    await new Promise<void>((resolve) => {
      this.server = app.listen(0, '127.0.0.1', () => resolve());
    });
  }

  async stop(): Promise<void> {
    await new Promise<void>((resolve) => this.server?.close(() => resolve()) ?? resolve());
  }

  private issueTokens(res: express.Response, session: string): void {
    const accessToken = `eyJ.fake-access.${randomUUID()}`;
    const refreshToken = `refresh-${randomUUID()}`;
    this.accessTokens.set(accessToken, session);
    this.liveRefreshTokens.set(refreshToken, session);
    res.append('Set-Cookie', `northgate_refresh=${refreshToken}; Path=/api/auth; HttpOnly; Secure; SameSite=Strict`);
    res.json({
      userId: '11111111-1111-4111-8111-111111111111',
      accessToken,
      tokenType: 'Bearer',
      expiresIn: Math.floor(this.accessTokenTtlMs / 1000),
      expiresAt: new Date(Date.now() + this.accessTokenTtlMs).toISOString(),
      sessionExpiresAt: new Date(Date.now() + 30 * 86_400_000).toISOString(),
    });
  }
}

function cookieOf(req: express.Request, name: string): string | null {
  for (const part of (req.headers.cookie ?? '').split(';')) {
    const [key, ...value] = part.trim().split('=');
    if (key === name) {
      return value.join('=');
    }
  }
  return null;
}
