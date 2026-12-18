import { normalizedBusinessId } from '@shared/contracts/quote.contract';
import express from 'express';
import type { Server } from 'node:http';
import type { AddressInfo } from 'node:net';
import { randomUUID } from 'node:crypto';

import { TEST_SERVICE_KEY } from './test-config';

/** The fake backend's only user. */
export const ADMIN_EMAIL = 'ada@northgate.test';

/**
 * Stand-in for the Spring backend with the rules the BFF depends on.
 * /api/auth: CSRF cookie + header on login, refresh and logout; refresh-token
 * rotation; reuse of a consumed refresh token revokes the session.
 * /api/quotes, /api/policies, /api/operations: Bearer token, Problem Details
 * on errors; Idempotency-Key on quote and policy commands (a replay returns the
 * stored response).
 */
export class FakeBackend {
  /** Calls that skipped the version (should stay empty). */
  readonly unversionedCalls: string[] = [];

  accessTokenTtlMs = 15 * 60_000;
  /** Slows /api/auth/refresh down, so concurrent refreshes overlap. */
  refreshDelayMs = 0;
  /** Permissions /api/auth/me returns; read at login and refresh. */
  permissions = ['QUOTE_READ', 'QUOTE_APPROVE'];
  readonly calls: string[] = [];
  /** Every /api/quotes, /api/policies and /api/operations request, in order. */
  readonly requests: {
    method: string;
    path: string;
    headers: { authorization?: string; idempotencyKey?: string; correlationId?: string };
  }[] = [];
  readonly quotes = new Map<string, Record<string, unknown>>();
  /** Users created through POST /api/users, by username. */
  readonly createdUsers = new Map<string, Record<string, unknown>>();
  /** Policy details (PolicyDetails shape) by policy id. */
  readonly policies = new Map<string, Record<string, unknown>>();
  /** FAILED outbox messages by event id. */
  readonly failedMessages = new Map<string, Record<string, unknown>>();
  /** /api/markets: versions and the periods in which they are in force. */
  readonly marketVersions: Record<string, unknown>[] = [];
  readonly marketPeriods = new Map<string, Record<string, unknown>>();
  /** Slows /api/operations/projections/rebuild down. */
  rebuildDelayMs = 0;

  /** Every POST /api/auth/temporary-password the BFF made, in order. */
  readonly temporaryPasswordRequests: {
    serviceKey?: string;
    login: string;
    temporaryPassword: string;
  }[] = [];
  /** Answer of /api/auth/temporary-password: issue (200), nothing to send (204) or fail (503). */
  temporaryPasswordMode: 'issue' | 'none' | 'fail' = 'issue';
  /** Slows /api/auth/temporary-password down for known accounts (hashing, storing). */
  temporaryPasswordDelayMs = 0;

  private server?: Server;
  private readonly users = new Map([['admin', 'correct-password']]);
  private temporaryPassword: string | null = null;
  private passwordChangeRequired = false;
  /** Sessions opened with the temporary password. */
  private readonly restrictedSessions = new Set<string>();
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
      // The BFF calls the versioned API (/api/v1/...); the routes here are unversioned.
      if (req.url.startsWith('/api/v1/')) {
        req.url = req.url.replace('/api/v1/', '/api/');
        req.originalUrl = req.url;
      } else if (req.url.startsWith('/api/')) {
        this.unversionedCalls.push(req.url);
      }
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
      const login = username.trim().toLowerCase() === ADMIN_EMAIL ? 'admin' : username;
      const session = randomUUID();
      if (login === 'admin' && password === this.temporaryPassword) {
        // The temporary password becomes the password and must be changed
        this.users.set('admin', password);
        this.temporaryPassword = null;
        this.passwordChangeRequired = true;
        this.revokeAllSessions();
      } else if (this.users.get(login) !== password) {
        res
          .status(401)
          .type('application/problem+json')
          .json({ status: 401, code: 'AUTHENTICATION_FAILED' });
        return;
      }
      if (this.passwordChangeRequired) {
        this.restrictedSessions.add(session);
      }
      this.issueTokens(res, session);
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
        email: ADMIN_EMAIL,
        firstName: 'Ada',
        lastName: 'Admin',
        fullName: 'Ada Admin',
        roles: ['ADMIN'],
        permissions: this.permissions,
        passwordChangeRequired: this.restrictedSessions.has(session),
      });
    });

    // BFF only (service key). The temporary password works next to the current one.
    app.post('/api/auth/temporary-password', async (req, res) => {
      const { login, temporaryPassword } = req.body as Record<string, string>;
      this.temporaryPasswordRequests.push({
        serviceKey: req.get('X-Service-Key'),
        login,
        temporaryPassword,
      });
      if (req.get('X-Service-Key') !== TEST_SERVICE_KEY) {
        problem(res, 403, 'ACCESS_DENIED');
        return;
      }
      if (this.temporaryPasswordMode === 'fail') {
        problem(res, 500, 'INTERNAL_ERROR');
        return;
      }
      const known = login === 'admin' || login.trim().toLowerCase() === ADMIN_EMAIL;
      if (!known || this.temporaryPasswordMode === 'none') {
        res.status(204).end();
        return;
      }
      await new Promise((resolve) => setTimeout(resolve, this.temporaryPasswordDelayMs));
      this.temporaryPassword = temporaryPassword;
      res.json({
        email: ADMIN_EMAIL,
        firstName: 'Ada',
        lastName: 'Admin',
        expiresAt: new Date(Date.now() + 30 * 60_000).toISOString(),
      });
    });

    // Bearer only (no CSRF), like the backend. Revokes every session of the user.
    app.post('/api/auth/change-password', (req, res) => {
      const session = this.accessTokens.get(
        (req.get('Authorization') ?? '').replace(/^Bearer /, ''),
      );
      if (!session || this.revokedSessions.has(session)) {
        problem(res, 401, 'AUTHENTICATION_FAILED');
        return;
      }
      const { currentPassword, newPassword } = req.body as Record<string, string>;
      if (this.users.get('admin') !== currentPassword) {
        problem(res, 400, 'INVALID_PASSWORD');
        return;
      }
      if (newPassword === currentPassword) {
        problem(res, 400, 'PASSWORD_REUSE_NOT_ALLOWED');
        return;
      }
      this.users.set('admin', newPassword);
      this.temporaryPassword = null;
      this.passwordChangeRequired = false;
      this.revokeAllSessions();
      res.append('Set-Cookie', 'northgate_refresh=; Path=/api/auth; Max-Age=0');
      res.status(204).end();
    });

    this.protectedApi(app);
    this.quoteRoutes(app);
    this.policyRoutes(app);
    this.operationRoutes(app);
    this.marketRoutes(app);
    this.userRoutes(app);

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
      businessIdType: null,
      businessIdNumber: null,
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
      createdBy: null,
      createdByName: null,
      reviewedBy: null,
      reviewedByName: null,
      reviewReason: null,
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

  /** Bearer token on every business route; Idempotency-Key on quote, policy and user commands. */
  private protectedApi(app: express.Express): void {
    app.use(
      [
        '/api/quotes',
        '/api/policies',
        '/api/operations',
        '/api/roles',
        '/api/users',
        '/api/markets',
      ],
      (req, res, next) => {
        this.requests.push({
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
        if (this.restrictedSessions.has(session)) {
          problem(res, 403, 'PASSWORD_CHANGE_REQUIRED');
          return;
        }
        next();
      },
    );

    const market = (
      currency: string,
      minimumInsuredValue: number,
      maximumInsuredValue: number,
      minimumPremium: number,
      threshold: number,
    ) => ({
      currency,
      marketId: 'EXERCISE_' + currency,
      marketVersion: 1,
      minimumInsuredValue,
      maximumInsuredValue,
      minimumPremium,
      riskLoadingThreshold: threshold,
      riskLoadingFactor: 1.1,
      manualReviewThreshold: threshold,
      rates: { OFFICE: 1.2, RETAIL_SHOP: 2.1, RESTAURANT: 3.4, WORKSHOP: 4.5 },
      startDateWindowDays: 60,
      coverageMonths: 12,
    });
    app.get('/api/quotes/markets', (_req, res) =>
      res.json({
        defaultCurrency: 'EUR',
        markets: [
          market('EUR', 10000, 2000000, 150, 500000),
          market('USD', 11000, 2150000, 160, 535000),
          market('COP', 38000000, 7500000000, 560000, 1880000000),
        ],
      }),
    );
    app.post('/api/quotes/simulations', (req, res) => res.json({ ...req.body, marketId: 'TEST' }));

    app.use(['/api/quotes', '/api/policies', '/api/users'], (req, res, next) => {
      // Simulations calculate without changing anything: no Idempotency-Key.
      if (req.method !== 'POST' || req.path.endsWith('/simulation')) {
        next();
        return;
      }
      const key = req.get('Idempotency-Key');
      if (!key) {
        problem(res, 400, 'IDEMPOTENCY_KEY_REQUIRED');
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
      next();
    });
  }

  /** Adds a projected, in-force policy (PolicyDetails shape) and returns it. */
  addPolicy(summary: Record<string, unknown> = {}): Record<string, unknown> {
    const policyId = randomUUID();
    const eur = (amount: number) => ({ amount, currency: 'EUR' });
    const details = {
      summary: {
        policyId,
        policyNumber: `POL-2027-${String(this.policies.size + 1).padStart(6, '0')}`,
        quoteId: randomUUID(),
        businessName: 'Trattoria Roma',
        businessType: 'RESTAURANT',
        status: 'ACTIVE',
        asOf: '2027-03-15',
        coverageStartDate: '2027-02-01',
        coverageEndDate: '2028-01-31',
        currency: 'EUR',
        currentInsuredValue: eur(250000),
        currentAnnualPremium: eur(1875.5),
        currentVersionNumber: 1,
        latestVersionNumber: 1,
        netPremium: eur(1875.5),
        scheduledCancellationDate: null,
        issuedAt: new Date().toISOString(),
        projectedAggregateVersion: 1,
        projectedAt: new Date().toISOString(),
        internalNote: 'backend only',
        ...summary,
      },
      versions: [
        {
          versionNumber: 1,
          previousVersionNumber: null,
          effectiveDate: '2027-02-01',
          insuredValue: eur(250000),
          annualPremium: eur(1875.5),
          reason: 'Issued',
          aggregateVersion: 1,
          createdAt: new Date().toISOString(),
          createdBy: randomUUID(),
        },
      ],
      latestCancellation: null as Record<string, unknown> | null,
      movements: [
        {
          movementId: randomUUID(),
          type: 'ISSUE',
          amount: eur(1875.5),
          effectiveDate: '2027-02-01',
          policyVersionNumber: 1,
          cancellationId: null,
          relatedMovementId: null,
          reason: 'Issued',
          aggregateVersion: 1,
          createdAt: new Date().toISOString(),
          performedBy: randomUUID(),
        },
      ],
      issueReason: 'Customer accepted',
      issuedBy: randomUUID(),
      marketId: 'EXERCISE_EUR',
      marketVersion: 1,
    };
    this.policies.set(policyId, details);
    return details;
  }

  /** Adds a FAILED outbox message and returns it. */
  addFailedMessage(overrides: Record<string, unknown> = {}): Record<string, unknown> {
    const eventId = randomUUID();
    const message = {
      eventId,
      eventType: 'PolicyIssued',
      routingKey: 'policy.issued',
      schemaVersion: 2,
      aggregateType: 'Policy',
      aggregateId: randomUUID(),
      aggregateVersion: 1,
      eventSequence: 1,
      correlationId: randomUUID(),
      occurredAt: new Date().toISOString(),
      attempts: 10,
      lastError: 'NOT_FOUND - no exchange',
      replayable: true,
      payload: { secret: 'never published' },
      ...overrides,
    };
    this.failedMessages.set(eventId, message);
    return message;
  }

  private policyRoutes(app: express.Express): void {
    const find = (req: express.Request, res: express.Response) => {
      const policy = this.policies.get(String(req.params['id']));
      if (!policy) {
        problem(res, 404, 'POLICY_NOT_FOUND');
      }
      return policy as PolicyRecord | undefined;
    };

    app.get('/api/policies', (req, res) => {
      const content = [...this.policies.values()]
        .map((policy) => policy['summary'] as Record<string, unknown>)
        .filter((summary) => !req.query['status'] || summary['status'] === req.query['status']);
      res.json({
        content,
        page: Number(req.query['page'] ?? 0),
        size: 20,
        totalElements: content.length,
        totalPages: 1,
      });
    });

    app.get('/api/policies/:id', (req, res) => {
      const policy = find(req, res);
      if (policy) {
        const { movements: _, ...details } = policy;
        res.json(details);
      }
    });

    app.get('/api/policies/:id/movements', (req, res) => {
      const policy = find(req, res);
      if (policy) {
        res.json({
          content: policy.movements,
          page: 0,
          size: 20,
          totalElements: policy.movements.length,
          totalPages: 1,
        });
      }
    });

    const nextVersion = (policy: PolicyRecord) => {
      policy.summary['projectedAggregateVersion'] =
        (policy.summary['projectedAggregateVersion'] as number) + 1;
      return policy.summary['projectedAggregateVersion'] as number;
    };

    app.post('/api/policies/:id/endorsements/simulation', (req, res) => {
      const policy = find(req, res);
      if (!policy) return;
      res.json({
        policyId: policy.summary['policyId'],
        effectiveDate: req.body.effectiveDate,
        termStart: '2027-01-01',
        termEnd: '2027-12-31',
        termDays: 365,
        remainingDays: 122,
        currency: 'EUR',
        currentInsuredValue: 45000,
        newInsuredValue: req.body.insuredValue,
        currentAnnualPremium: 150,
        newAnnualPremium: 150,
        businessType: 'RETAIL_SHOP',
        ratePerMille: 2.1,
        minimumPremium: 150,
        riskLoadingThreshold: 500000,
        riskLoadingFactor: 1.1,
        annualPremiumDifference: 0,
        currentBreakdown: {
          insuredValue: 45000,
          basePremium: 94.5,
          riskLoading: 0,
          riskLoadingApplied: false,
          minimumPremiumAdjustment: 55.5,
          annualPremium: 150,
        },
        newBreakdown: {
          insuredValue: 60000,
          basePremium: 126,
          riskLoading: 0,
          riskLoadingApplied: false,
          minimumPremiumAdjustment: 24,
          annualPremium: 150,
        },
        financialImpact: 0,
      });
    });
    app.post('/api/policies/:id/cancel/simulation', (req, res) => {
      const policy = find(req, res);
      if (!policy) return;
      res.json({
        policyId: policy.summary['policyId'],
        effectiveDate: req.body.effectiveDate,
        termStart: '2027-01-01',
        termEnd: '2027-12-31',
        termDays: 365,
        remainingDays: 122,
        currency: 'EUR',
        annualPremium: 2000,
        refund: 937.75,
      });
    });
    app.post('/api/policies/:id/endorsements', (req, res) => {
      const policy = find(req, res);
      if (!policy) {
        return;
      }
      const versionNumber = (policy.summary['latestVersionNumber'] as number) + 1;
      policy.summary['latestVersionNumber'] = versionNumber;
      res
        .status(201)
        .location(`/api/policies/${policy.summary['policyId']}`)
        .json({
          policyId: policy.summary['policyId'],
          policyVersionNumber: versionNumber,
          effectiveDate: req.body.effectiveDate,
          annualPremium: 2250.6,
          financialImpact: 250.12,
          currency: 'EUR',
          aggregateVersion: nextVersion(policy),
        });
    });

    app.post('/api/policies/:id/endorsements/:version/withdraw', (req, res) => {
      const policy = find(req, res);
      if (!policy) {
        return;
      }
      const latest = policy.summary['latestVersionNumber'] as number;
      if (Number(req.params['version']) !== latest || latest < 2) {
        problem(res, 409, 'ENDORSEMENT_NOT_PENDING');
        return;
      }
      res.json({
        policyId: policy.summary['policyId'],
        versionNumber: latest,
        endorsementEffectiveDate: '2027-03-01',
        status: 'ACTIVE',
        reversalAmount: -250.12,
        financialImpact: -250.12,
        currency: 'EUR',
        aggregateVersion: nextVersion(policy),
      });
    });

    app.post('/api/policies/:id/cancel', (req, res) => {
      const policy = find(req, res);
      if (!policy) {
        return;
      }
      if (policy.latestCancellation?.['status'] === 'SCHEDULED') {
        problem(res, 409, 'CANCELLATION_ALREADY_SCHEDULED');
        return;
      }
      const cancellationId = randomUUID();
      policy.latestCancellation = {
        cancellationId,
        status: 'SCHEDULED',
        effectiveDate: req.body.effectiveDate,
        reason: req.body.reason,
        requestedAt: new Date().toISOString(),
        requestedBy: randomUUID(),
        withdrawnAt: null,
        withdrawnBy: null,
        withdrawalReason: null,
      };
      res.json({
        policyId: policy.summary['policyId'],
        cancellationId,
        status: 'SCHEDULED',
        effectiveDate: req.body.effectiveDate,
        refund: 937.75,
        financialImpact: -937.75,
        currency: 'EUR',
        aggregateVersion: nextVersion(policy),
      });
    });

    app.post('/api/policies/:id/cancellation/withdraw', (req, res) => {
      const policy = find(req, res);
      if (!policy) {
        return;
      }
      const cancellation = policy.latestCancellation;
      if (cancellation?.['status'] !== 'SCHEDULED') {
        problem(res, 409, 'CANCELLATION_NOT_SCHEDULED');
        return;
      }
      Object.assign(cancellation, {
        status: 'WITHDRAWN',
        withdrawnAt: new Date().toISOString(),
        withdrawnBy: randomUUID(),
        withdrawalReason: req.body.reason,
      });
      res.json({
        policyId: policy.summary['policyId'],
        cancellationId: cancellation['cancellationId'],
        status: 'WITHDRAWN',
        cancellationEffectiveDate: cancellation['effectiveDate'],
        reversalAmount: 937.75,
        financialImpact: 937.75,
        currency: 'EUR',
        aggregateVersion: nextVersion(policy),
      });
    });
  }

  /** Adds a version of a market (and, with inForce, an open-ended period from 2000). */
  addMarketVersion(
    overrides: Record<string, unknown> = {},
    inForce = false,
  ): Record<string, unknown> {
    const version = {
      marketId: 'EXERCISE_EUR',
      version: 1,
      currency: 'EUR',
      minimumInsuredValue: 10000,
      maximumInsuredValue: 2000000,
      minimumPremium: 150,
      riskLoadingThreshold: 500000,
      riskLoadingFactor: 1.1,
      manualReviewThreshold: 500000,
      rates: { OFFICE: 1.2, RETAIL_SHOP: 2.1, RESTAURANT: 3.4, WORKSHOP: 4.5 },
      createdAt: '2026-12-01T00:00:00Z',
      createdBy: null,
      internalNote: 'backend only',
      ...overrides,
    };
    this.marketVersions.push(version);
    if (inForce) {
      this.addMarketPeriod({
        marketId: version.marketId,
        version: version.version,
        currency: version.currency,
      });
    }
    return version;
  }

  addMarketPeriod(overrides: Record<string, unknown> = {}): Record<string, unknown> {
    const period = {
      activationId: randomUUID(),
      marketId: 'EXERCISE_EUR',
      version: 1,
      currency: 'EUR',
      validFrom: '2000-01-01T00:00:00Z',
      validTo: null,
      status: 'ACTIVE',
      createdAt: '2026-12-01T00:00:00Z',
      createdBy: null,
      endedAt: null,
      endedBy: null,
      ...overrides,
    };
    this.marketPeriods.set(period.activationId as string, period);
    return period;
  }

  private marketRoutes(app: express.Express): void {
    app.get('/api/markets', (_req, res) => {
      res.json({
        now: new Date().toISOString(),
        versions: this.marketVersions,
        periods: [...this.marketPeriods.values()],
      });
    });

    app.post('/api/markets/versions', (req, res) => {
      const body = req.body as Record<string, unknown>;
      const latest = this.marketVersions.filter((v) => v['marketId'] === body['marketId']).length;
      res.status(201).json(this.addMarketVersion({ ...body, version: latest + 1 }));
    });

    app.post('/api/markets/periods', (req, res) => {
      const body = req.body as Record<string, unknown>;
      const version = this.marketVersions.find(
        (v) => v['marketId'] === body['marketId'] && v['version'] === body['version'],
      );
      if (!version) {
        problem(res, 404, 'MARKET_VERSION_NOT_FOUND');
        return;
      }
      const open = [...this.marketPeriods.values()].filter(
        (p) => p['currency'] === version['currency'] && p['status'] !== 'ENDED',
      );
      if (open.length > 0 && body['replace'] !== true) {
        problem(res, 409, 'MARKET_ACTIVATION_OVERLAP');
        return;
      }
      const validFrom = (body['validFrom'] as string | undefined) ?? new Date().toISOString();
      for (const period of open) {
        period['validTo'] = validFrom;
      }
      const period = this.addMarketPeriod({
        marketId: version['marketId'],
        version: version['version'],
        currency: version['currency'],
        validFrom,
        validTo: body['validTo'] ?? null,
        status: Date.parse(validFrom) > Date.now() ? 'SCHEDULED' : 'ACTIVE',
      });
      res.status(201).json(period);
    });

    app.post('/api/markets/periods/:id/end', (req, res) => {
      const period = this.marketPeriods.get(req.params.id);
      if (!period) {
        problem(res, 404, 'MARKET_ACTIVATION_NOT_FOUND');
        return;
      }
      const endAt = (req.body as Record<string, unknown> | undefined)?.['endAt'] as
        string | undefined;
      Object.assign(period, {
        validTo: endAt ?? new Date().toISOString(),
        status: endAt ? period['status'] : 'ENDED',
        endedAt: new Date().toISOString(),
      });
      res.json(period);
    });

    app.delete('/api/markets/periods/:id', (req, res) => {
      const period = this.marketPeriods.get(req.params.id);
      if (!period) {
        problem(res, 404, 'MARKET_ACTIVATION_NOT_FOUND');
        return;
      }
      if (period['status'] !== 'SCHEDULED') {
        problem(res, 409, 'MARKET_ACTIVATION_NOT_CHANGEABLE');
        return;
      }
      this.marketPeriods.delete(req.params.id);
      res.status(204).end();
    });
  }

  private operationRoutes(app: express.Express): void {
    app.get('/api/operations/outbox', (_req, res) => {
      res.json({
        pending: 2,
        processing: 0,
        published: 40,
        failed: this.failedMessages.size,
        oldestUnpublishedOccurredAt: null,
        publisherEnabled: true,
        internalNote: 'backend only',
      });
    });

    app.get('/api/operations/outbox/failed', (req, res) => {
      const limit = Number(req.query['limit'] ?? 50);
      res.json([...this.failedMessages.values()].slice(0, limit));
    });

    app.post('/api/operations/outbox/:eventId/replay', (req, res) => {
      const message = this.failedMessages.get(req.params.eventId);
      if (!message) {
        problem(res, 409, 'OUTBOX_MESSAGE_NOT_FAILED');
        return;
      }
      if (!message['replayable']) {
        problem(res, 409, 'OUTBOX_MESSAGE_NOT_REPLAYABLE');
        return;
      }
      this.failedMessages.delete(req.params.eventId);
      res.json({
        eventId: message['eventId'],
        eventType: message['eventType'],
        routingKey: message['routingKey'],
        previousAttempts: message['attempts'],
        previousError: message['lastError'],
        replayedAt: new Date().toISOString(),
        auditEventId: randomUUID(),
      });
    });

    app.get('/api/operations/projections/stalled', (_req, res) => {
      res.json([
        {
          aggregateId: randomUUID(),
          consumer: 'policy-read-model',
          lastAppliedVersion: 3,
          lowestStagedVersion: 5,
          highestStagedVersion: 6,
          stagedEventCount: 2,
          oldestStagedAt: new Date().toISOString(),
        },
      ]);
    });

    app.get('/api/operations/projections/checkpoints/:aggregateId', (req, res) => {
      res.json([
        {
          aggregateId: req.params.aggregateId,
          consumer: 'policy-read-model',
          lastAppliedVersion: 3,
          lastAppliedEventId: randomUUID(),
          lastAppliedAt: new Date().toISOString(),
        },
      ]);
    });

    let rebuilding = false;
    app.post('/api/operations/projections/rebuild', async (_req, res) => {
      if (rebuilding) {
        problem(res, 409, 'CONCURRENT_MODIFICATION');
        return;
      }
      rebuilding = true;
      const startedAt = new Date().toISOString();
      await new Promise((resolve) => setTimeout(resolve, this.rebuildDelayMs));
      rebuilding = false;
      res.json({
        rebuildId: randomUUID(),
        startedAt,
        finishedAt: new Date().toISOString(),
        eventsRead: 120,
        eventsReplayed: 118,
        eventsSkipped: 2,
        stalledAggregates: 0,
      });
    });
  }

  private userRoutes(app: express.Express): void {
    const roles = [
      { role: 'ADMIN', permissions: ['USER_CREATE', 'ROLE_ASSIGN', 'QUOTE_READ', 'POLICY_READ'] },
      { role: 'AGENT', permissions: ['QUOTE_CREATE', 'QUOTE_READ', 'POLICY_READ'] },
      { role: 'RISK_ANALYST', permissions: ['QUOTE_READ', 'QUOTE_APPROVE'] },
    ];

    app.get('/api/roles', (_req, res) => {
      res.json(roles);
    });

    app.post('/api/users', (req, res) => {
      const taken = [...this.createdUsers.values()].some(
        (user) =>
          user['username'] === req.body.username ||
          user['email'] === String(req.body.email).toLowerCase() ||
          user['idNumber'] === req.body.idNumber,
      );
      if (taken) {
        problem(res, 409, 'USER_ALREADY_EXISTS');
        return;
      }
      const user = {
        ...req.body,
        email: String(req.body.email).toLowerCase(),
        userId: randomUUID(),
      };
      this.createdUsers.set(req.body.username, user);
      res.status(201).location(`/api/users/${user.userId}`).json({
        userId: user.userId,
        username: user.username,
        email: user.email,
        roles: user.roles,
        initialPasswordExpiresAt: '2027-01-04T10:00:00Z',
      });
    });
  }

  private quoteRoutes(app: express.Express): void {
    const notFound = (res: express.Response) => problem(res, 404, 'QUOTE_NOT_FOUND');

    app.get('/api/quotes', (req, res) => {
      const content = [...this.quotes.values()].filter(
        (quote) =>
          (!req.query['status'] || quote['status'] === req.query['status']) &&
          (!req.query['businessIdNumber'] ||
            quote['businessIdNumber'] === req.query['businessIdNumber']),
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
      const currency = req.body.currency ?? 'EUR';
      const quote = this.addQuote({
        marketId: 'EXERCISE_' + currency,
        insuredValue: { amount: req.body.insuredValue, currency },
        annualPremium: { amount: 1875.5, currency },
        businessIdType: req.body.businessIdType,
        businessIdNumber: normalizedBusinessId(req.body.businessIdNumber),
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

type PolicyRecord = {
  summary: Record<string, unknown>;
  latestCancellation: Record<string, unknown> | null;
  movements: Record<string, unknown>[];
};

function problem(res: express.Response, status: number, code: string): void {
  res.status(status).type('application/problem+json').json({ status, code });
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
