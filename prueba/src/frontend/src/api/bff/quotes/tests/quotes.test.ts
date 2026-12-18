import { randomUUID } from 'node:crypto';

import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { startBffServer, type RunningBff } from '../../testing/bff-server';
import { Browser } from '../../testing/browser';
import { FakeBackend } from '../../testing/fake-backend';
import { testConfig } from '../../testing/test-config';

const ALL_PERMISSIONS = [
  'QUOTE_READ',
  'QUOTE_CREATE',
  'QUOTE_APPROVE',
  'QUOTE_REJECT',
  'POLICY_ISSUE',
];

const newQuote = {
  businessName: 'Trattoria Roma',
  businessIdType: 'VAT',
  businessIdNumber: 'ES1234',
  businessType: 'RESTAURANT',
  insuredValue: 250000,
  startDate: '2027-01-01',
  validityDays: 15,
  reason: 'Walk-in customer',
};

describe('BFF quotes (/api/quotes)', () => {
  let backend: FakeBackend;
  let bff: RunningBff;

  beforeEach(async () => {
    backend = new FakeBackend();
    backend.permissions = ALL_PERMISSIONS;
    await backend.start();
    bff = await startBffServer(testConfig(backend.url));
  });

  afterEach(async () => {
    await bff.close();
    await backend.stop();
  });

  async function signedIn(): Promise<Browser> {
    const browser = new Browser(bff.baseUrl);
    expect((await browser.login()).status).toBe(200);
    return browser;
  }

  it('reads markets with create permission', async () => {
    const browser = await signedIn();
    const response = await browser.request('GET', '/api/quotes/markets');
    expect(response.status).toBe(200);
    expect(backend.requests.at(-1)?.path).toBe('/api/quotes/markets');
  });
  it('validates and forwards simulations without a command key', async () => {
    const browser = await signedIn();
    const path = '/api/quotes/simulations';
    const body = { businessType: 'OFFICE', insuredValues: [10000] };
    for (const insuredValues of [[], [0], [-1], ['10000'], Array(21).fill(10000)]) {
      expect((await browser.request('POST', path, { ...body, insuredValues })).status).toBe(400);
    }
    expect(backend.requests).toHaveLength(0);
    const response = await browser.request('POST', path, body);
    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ ...body, marketId: 'TEST' });
    expect(backend.requests[0].headers.idempotencyKey).toBeUndefined();
    backend.permissions = ['QUOTE_READ'];
    expect((await (await signedIn()).request('POST', path, body)).status).toBe(403);
  });

  it('preloads only authorized quotations for SSR without serializing session secrets', async () => {
    backend.addQuote();
    const browser = await signedIn();
    const text = await (await browser.request('GET', '/quotes')).text();
    expect(JSON.parse(text).quotes.content[0].businessName).toBe('Trattoria Roma');
    expect(text).not.toContain('eyJ');
    expect(text).not.toContain('internalNote');
    await browser.request('GET', '/risk-review');
    expect(backend.requests[1].path).toContain('reviewStatus=PENDING');
    expect(backend.requests[1].path).toContain('status=OPEN');
    await browser.request('GET', '/risk-review?view=history');
    expect(decodeURIComponent(backend.requests[2].path)).toContain(
      'reviewStatus=APPROVED,REJECTED',
    );
    expect(backend.requests[2].path).not.toContain('status=');
  });

  it('skips SSR quote requests without read permission', async () => {
    backend.permissions = [];
    const browser = await signedIn();
    const context = await (await browser.request('GET', '/quotes')).json();
    expect(context.quotes).toBeUndefined();
    expect(backend.requests).toHaveLength(0);
  });

  function command(
    browser: Browser,
    path: string,
    body: unknown,
    key: string = randomUUID(),
  ): Promise<Response> {
    return browser.request('POST', path, body, { 'Idempotency-Key': key });
  }

  it('requires a session, and the permission, before calling the backend', async () => {
    expect((await new Browser(bff.baseUrl).request('GET', '/api/quotes')).status).toBe(401);

    backend.permissions = ['QUOTE_READ'];
    const reader = await signedIn();
    const denied = await command(reader, '/api/quotes', newQuote);

    expect(denied.status).toBe(403);
    expect((await denied.json()).code).toBe('ACCESS_DENIED');
    expect(backend.requests).toHaveLength(0);
  });

  it('searches with the validated query and the session token, and returns only documented fields', async () => {
    backend.addQuote();
    backend.addQuote({ status: 'ISSUED' });
    const browser = await signedIn();
    const correlationId = randomUUID();

    const response = await browser.request(
      'GET',
      '/api/quotes?status=OPEN&page=0&ignored=x',
      undefined,
      {
        'X-Correlation-ID': correlationId,
      },
    );
    const text = await response.text();

    expect(response.status).toBe(200);
    const page = JSON.parse(text);
    expect(page.content).toHaveLength(1);
    expect(page.content[0].businessName).toBe('Trattoria Roma');
    expect(page.content[0].annualPremium).toEqual({ amount: 1875.5, currency: 'EUR' });
    expect(text).not.toContain('internalNote');
    expect(text).not.toContain('eyJ');

    const [sent] = backend.requests;
    expect(sent.path).toBe('/api/quotes?status=OPEN&page=0');
    expect(sent.headers.authorization).toMatch(/^Bearer eyJ/);
    expect(sent.headers.correlationId).toBe(correlationId);
  });

  it('rejects an invalid query or quote id without calling the backend', async () => {
    const browser = await signedIn();

    expect((await browser.request('GET', '/api/quotes?status=DELETED')).status).toBe(400);
    expect((await browser.request('GET', '/api/quotes?size=500')).status).toBe(400);
    expect((await browser.request('GET', '/api/quotes?status=OPEN&status=ISSUED')).status).toBe(
      400,
    );
    expect((await browser.request('GET', '/api/quotes/not-a-uuid')).status).toBe(400);
    expect(backend.requests).toHaveLength(0);
  });

  it('reports invalid fields in the backend Problem Details shape (errors[])', async () => {
    const browser = await signedIn();
    const response = await command(browser, '/api/quotes', { ...newQuote, businessType: 'CASINO' });

    expect(response.status).toBe(400);
    expect(response.headers.get('content-type')).toContain('application/problem+json');
    const problem = await response.json();
    expect(problem).toMatchObject({
      type: 'urn:northgate:error:validation-error',
      title: 'Bad Request',
      status: 400,
      instance: '/api/quotes',
      code: 'VALIDATION_ERROR',
    });
    expect(problem.detail).toContain('businessType');
    expect(problem.errors).toEqual([
      expect.objectContaining({ field: 'businessType', code: expect.any(String) }),
    ]);
  });

  it('gets a quote, and passes the backend 404 Problem Details through', async () => {
    const quote = backend.addQuote();
    const browser = await signedIn();

    const found = await browser.request('GET', `/api/quotes/${quote['quoteId']}`);
    expect(found.status).toBe(200);
    expect((await found.json()).quoteId).toBe(quote['quoteId']);

    const missing = await browser.request('GET', `/api/quotes/${randomUUID()}`);
    expect(missing.status).toBe(404);
    expect((await missing.json()).code).toBe('QUOTE_NOT_FOUND');
  });

  it('creates a quote: CSRF, Idempotency-Key and body are required', async () => {
    const browser = await signedIn();

    const noCsrf = await browser.request('POST', '/api/quotes', newQuote, {
      'Idempotency-Key': randomUUID(),
      'X-XSRF-TOKEN': 'forged',
    });
    expect(noCsrf.status).toBe(403);
    expect((await browser.request('POST', '/api/quotes', newQuote)).status).toBe(400); // no Idempotency-Key
    expect(
      (await command(browser, '/api/quotes', { ...newQuote, businessType: 'CASINO' })).status,
    ).toBe(400);
    expect(
      (await command(browser, '/api/quotes', { ...newQuote, startDate: '2027-02-30' })).status,
    ).toBe(400);
    expect((await command(browser, '/api/quotes', { ...newQuote, validityDays: 31 })).status).toBe(
      400,
    );
    expect(backend.requests).toHaveLength(0);

    const created = await command(browser, '/api/quotes', newQuote);
    const body = await created.json();

    expect(created.status).toBe(201);
    expect(created.headers.get('Location')).toBe(`/api/quotes/${body.quoteId}`);
    expect(body).toEqual({ quoteId: body.quoteId, aggregateVersion: 1 });
  });

  it('forwards the Idempotency-Key, so a retried command is replayed and not executed twice', async () => {
    const browser = await signedIn();
    const key = randomUUID();

    const first = await (await command(browser, '/api/quotes', newQuote, key)).json();
    const retry = await command(browser, '/api/quotes', newQuote, key);

    expect(retry.status).toBe(201);
    expect((await retry.json()).quoteId).toBe(first.quoteId);
    expect(backend.quotes.size).toBe(1);
    expect(backend.requests.map((request) => request.headers.idempotencyKey)).toEqual([key, key]);
  });

  it('approves, rejects and issues; backend conflicts pass through', async () => {
    const browser = await signedIn();
    const approved = backend.addQuote();
    const rejected = backend.addQuote();

    const approve = await command(browser, `/api/quotes/${approved['quoteId']}/approve`, {
      reason: 'Risk accepted',
    });
    expect(approve.status).toBe(200);
    expect(await approve.json()).toEqual({ quoteId: approved['quoteId'], aggregateVersion: 2 });

    const again = await command(browser, `/api/quotes/${approved['quoteId']}/approve`, {
      reason: 'Twice',
    });
    expect(again.status).toBe(409);
    expect((await again.json()).code).toBe('INVALID_QUOTE_STATE');

    const reject = await command(browser, `/api/quotes/${rejected['quoteId']}/reject`, {
      reason: 'Too risky',
    });
    expect(reject.status).toBe(200);

    const issue = await command(browser, `/api/quotes/${approved['quoteId']}/issue`, {
      reason: 'Customer accepted',
    });
    expect(issue.status).toBe(201);
    expect((await issue.json()).policyId).toBe(
      backend.quotes.get(approved['quoteId'] as string)!['policyId'],
    );

    expect(
      (await command(browser, `/api/quotes/${rejected['quoteId']}/approve`, { reason: ' ' }))
        .status,
    ).toBe(400);
  });

  it('refreshes an expiring access token before calling the backend', async () => {
    backend.accessTokenTtlMs = 30_000; // inside the refresh margin
    const browser = await signedIn();
    backend.accessTokenTtlMs = 15 * 60_000;

    expect((await browser.request('GET', '/api/quotes')).status).toBe(200);
    expect(backend.count('/api/auth/refresh')).toBe(1);
  });
});
