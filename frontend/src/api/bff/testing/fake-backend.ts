import express from 'express';
import type { Server } from 'node:http';
import type { AddressInfo } from 'node:net';
import { randomUUID } from 'node:crypto';

/**
 * Stand-in for the Spring backend with the rules the BFF depends on.
 * /api/auth: CSRF cookie + header on login, refresh and logout; refresh-token
 * rotation; reuse of a consumed refresh token revokes the session.
 * /api/quotes: Bearer token, Idempotency-Key on commands (a replay returns the
 * stored response), Problem Details on errors.
 */
export class FakeBackend {
  accessTokenTtlMs = 15 * 60_000;
  /** Slows /api/auth/refresh down, so concurrent refreshes overlap. */
  refreshDelayMs = 0;
  /** Permissions /api/auth/me returns; read at login and refresh. */
  permissions = ['QUOTE_READ', 'QUOTE_APPROVE'];
  readonly calls: string[] = [];
  /** Headers of every /api/quotes request, in order. */
  readonly quoteRequests: {
    method: string;
    path: string;
    headers: { authorization?: string; idempotencyKey?: string; correlationId?: string };
  }[] = [];
  readonly quotes = new Map<string, Record<string, unknown>>();

  private server?: Server;
  private readonly users = new Map([['admin', 'correct-password']]);
  /** refresh token → session id */
  private readonly liveRefreshTokens = new Map<string, string>();
  private readonly consumedRefreshTokens = new Map<string, string>();
  private readonly revokedSessions = new Set<string>();
  private readonly accessTokens = new Map<string, string>();
  /** Idempotency-Key → stored response. */
  private readonly idempotent = new Map<string, { status: number; body: unknown }>();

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
        res
          .status(401)
          .type('application/problem+json')
          .json({ status: 401, code: 'AUTHENTICATION_FAILED' });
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
        permissions: this.permissions,
      });
    });

    this.quoteRoutes(app);

    await new Promise<void>((resolve) => {
      this.server = app.listen(0, '127.0.0.1', () => resolve());
    });
  }

  async stop(): Promise<void> {
    await new Promise<void>((resolve) => this.server?.close(() => resolve()) ?? resolve());
  }

  /** Adds a projected quote and returns it. */
  addQuote(overrides: Record<string, unknown> = {}): Record<string, unknown> {
    const quoteId = randomUUID();
    const quote = {
      quoteId,
      businessName: 'Trattoria Roma',
      businessType: 'RESTAURANT',
      insuredValue: { amount: 250000, currency: 'EUR' },
      annualPremium: { amount: 1875.5, currency: 'EUR' },
      status: 'OPEN',
      reviewStatus: 'PENDING',
      manualReviewRequired: true,
      startDate: '2027-01-01',
      createdAt: new Date().toISOString(),
      expiresAt: new Date(Date.now() + 30 * 86_400_000).toISOString(),
      reviewedAt: null,
      issuedAt: null,
      policyId: null,
      marketId: 'EXERCISE_EUR',
      marketVersion: 1,
      projectedAggregateVersion: 1,
      projectedAt: new Date().toISOString(),
      evaluatedAt: new Date().toISOString(),
      internalNote: 'backend only',
      ...overrides,
    };
    this.quotes.set(quoteId, quote);
    return quote;
  }

  private quoteRoutes(app: express.Express): void {
    const notFound = (res: express.Response) =>
      res
        .status(404)
        .type('application/problem+json')
        .json({ status: 404, code: 'QUOTE_NOT_FOUND' });

    app.use('/api/quotes', (req, res, next) => {
      this.quoteRequests.push({
        method: req.method,
        path: req.originalUrl,
        headers: {
          authorization: req.get('Authorization'),
          idempotencyKey: req.get('Idempotency-Key'),
          correlationId: req.get('X-Correlation-ID'),
        },
      });
      const session = this.accessTokens.get(
        (req.get('Authorization') ?? '').replace(/^Bearer /, ''),
      );
      if (!session || this.revokedSessions.has(session)) {
        res.status(401).json({ status: 401, code: 'AUTHENTICATION_FAILED' });
        return;
      }
      if (req.method === 'POST') {
        const key = req.get('Idempotency-Key');
        if (!key) {
          res
            .status(400)
            .type('application/problem+json')
            .json({ status: 400, code: 'IDEMPOTENCY_KEY_REQUIRED' });
          return;
        }
        const stored = this.idempotent.get(key);
        if (stored) {
          res.status(stored.status).json(stored.body);
          return;
        }
        const json = res.json.bind(res);
        res.json = (body: unknown) => {
          if (res.statusCode < 400) {
            this.idempotent.set(key, { status: res.statusCode, body });
          }
          return json(body);
        };
      }
      next();
    });

    app.get('/api/quotes', (req, res) => {
      const content = [...this.quotes.values()].filter(
        (quote) => !req.query['status'] || quote['status'] === req.query['status'],
      );
      res.json({
        content,
        page: Number(req.query['page'] ?? 0),
        size: 20,
        totalElements: content.length,
        totalPages: 1,
      });
    });

    app.get('/api/quotes/:id', (req, res) => {
      const quote = this.quotes.get(req.params.id);
      if (!quote) {
        notFound(res);
        return;
      }
      res.json(quote);
    });

    app.post('/api/quotes', (req, res) => {
      const quote = this.addQuote({
        businessName: req.body.businessName,
        businessType: req.body.businessType,
      });
      res
        .status(201)
        .location(`/api/quotes/${quote['quoteId']}`)
        .json({ quoteId: quote['quoteId'], aggregateVersion: 1 });
    });

    const decide = (action: string, change: Record<string, unknown>) =>
      app.post(`/api/quotes/:id/${action}`, (req, res) => {
        const quote = this.quotes.get(req.params.id);
        if (!quote) {
          notFound(res);
          return;
        }
        if (quote['reviewStatus'] !== 'PENDING' && action !== 'issue') {
          res
            .status(409)
            .type('application/problem+json')
            .json({ status: 409, code: 'INVALID_QUOTE_STATE' });
          return;
        }
        const version = (quote['projectedAggregateVersion'] as number) + 1;
        Object.assign(quote, change, { projectedAggregateVersion: version });
        if (action === 'issue') {
          const policyId = randomUUID();
          quote['policyId'] = policyId;
          res.status(201).json({ policyId, aggregateVersion: version });
          return;
        }
        res.json({ quoteId: quote['quoteId'], aggregateVersion: version });
      });
    decide('approve', { reviewStatus: 'APPROVED' });
    decide('reject', { reviewStatus: 'REJECTED' });
    decide('issue', { status: 'ISSUED' });
  }

  private issueTokens(res: express.Response, session: string): void {
    const accessToken = `eyJ.fake-access.${randomUUID()}`;
    const refreshToken = `refresh-${randomUUID()}`;
    this.accessTokens.set(accessToken, session);
    this.liveRefreshTokens.set(refreshToken, session);
    res.append(
      'Set-Cookie',
      `northgate_refresh=${refreshToken}; Path=/api/auth; HttpOnly; Secure; SameSite=Strict`,
    );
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
