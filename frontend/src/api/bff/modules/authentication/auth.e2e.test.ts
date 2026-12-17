import cookieParser from 'cookie-parser';
import express from 'express';
import type { Server } from 'node:http';
import type { AddressInfo } from 'node:net';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { BffConfig, createBff } from '../../app';
import { Browser, ORIGIN } from '../../testing/browser';
import { FakeBackend } from '../../testing/fake-backend';
import { testConfig } from '../../testing/test-config';

const SESSION_COOKIE = 'ng_session';

describe('BFF token handler (ADR 0005)', () => {
  let backend: FakeBackend;
  let server: Server;
  let baseUrl: string;

  async function startBff(
    overrides: { server?: Partial<BffConfig['server']>; security?: Partial<BffConfig['security']> } = {},
  ): Promise<void> {
    const config = testConfig(backend.url, overrides);
    const app = express();
    const bff = createBff(config);
    app.use('/api', bff.router);
    // Stand-in for an SSR page load (server.ts)
    app.get('/page', cookieParser(), (req, res) => {
      bff.ensureCsrfCookie(req, res);
      res.status(200).send('page');
    });
    await new Promise<void>((resolve) => {
      server = app.listen(0, '127.0.0.1', () => resolve());
    });
    baseUrl = `http://127.0.0.1:${(server.address() as AddressInfo).port}`;
  }

  beforeEach(async () => {
    backend = new FakeBackend();
    await backend.start();
    await startBff();
  });

  afterEach(async () => {
    await new Promise<void>((resolve) => server.close(() => resolve()));
    await backend.stop();
  });

  it('logs in and gives the browser a session cookie but never a token', async () => {
    const browser = new Browser(baseUrl);
    const response = await browser.login();
    const text = await response.text();

    expect(response.status).toBe(200);
    expect(JSON.parse(text).user.fullName).toBe('Ada Admin');
    expect(JSON.parse(text).user.permissions).toEqual(['QUOTE_READ', 'QUOTE_APPROVE']);

    const sessionCookie = browser.lastSetCookies.find((c) => c.startsWith(`${SESSION_COOKIE}=`))!;
    expect(sessionCookie).toMatch(/HttpOnly/);
    expect(sessionCookie).toMatch(/SameSite=Lax/);
    expect(sessionCookie).toMatch(/Path=\//);

    const everythingTheBrowserSaw = text + JSON.stringify([...response.headers]);
    expect(everythingTheBrowserSaw).not.toContain('eyJ');
    expect(everythingTheBrowserSaw).not.toContain('refresh-');
    expect(everythingTheBrowserSaw).not.toContain('northgate_refresh');
  });

  it('returns the session to its owner and 401 without a cookie or with a forged one', async () => {
    const browser = new Browser(baseUrl);
    await browser.login();

    const session = await browser.request('GET', '/api/auth/session');
    expect(session.status).toBe(200);
    expect((await session.json()).user.username).toBe('admin');

    expect((await new Browser(baseUrl).request('GET', '/api/auth/session')).status).toBe(401);

    const forger = new Browser(baseUrl);
    forger.cookies.set(SESSION_COOKIE, 'forged-session-id');
    expect((await forger.request('GET', '/api/auth/session')).status).toBe(401);
  });

  it('passes the backend 401 through unchanged for wrong credentials', async () => {
    const response = await new Browser(baseUrl).login('admin', 'wrong-password');

    expect(response.status).toBe(401);
    expect((await response.json()).code).toBe('AUTHENTICATION_FAILED');
  });

  it('rejects mutations without a CSRF token, with a mismatched one, or from a foreign origin', async () => {
    const noToken = new Browser(baseUrl);
    expect((await noToken.request('POST', '/api/auth/login', { username: 'admin', password: 'x' })).status).toBe(403);

    const mismatched = new Browser(baseUrl);
    await mismatched.csrf();
    const wrongHeader = await mismatched.request(
      'POST',
      '/api/auth/login',
      { username: 'admin', password: 'correct-password' },
      { 'X-XSRF-TOKEN': 'something-else' },
    );
    expect(wrongHeader.status).toBe(403);

    const foreign = new Browser(baseUrl);
    await foreign.csrf();
    const fromEvil = await foreign.request(
      'POST',
      '/api/auth/login',
      { username: 'admin', password: 'correct-password' },
      { Origin: 'https://evil.example' },
    );
    expect(fromEvil.status).toBe(403);
    expect(backend.count('/api/auth/login')).toBe(0);
  });

  it('rejects a CSRF token issued for another session (token bound to the session)', async () => {
    const victim = new Browser(baseUrl);
    await victim.login();

    const attacker = new Browser(baseUrl);
    await attacker.csrf();
    victim.cookies.set('XSRF-TOKEN', attacker.cookies.get('XSRF-TOKEN')!);

    expect((await victim.request('POST', '/api/auth/logout')).status).toBe(403);
  });

  it('refreshes once for many concurrent requests, so reuse detection never ends the session', async () => {
    backend.accessTokenTtlMs = 30_000; // inside the 60 s refresh margin: every request needs a refresh
    const browser = new Browser(baseUrl);
    await browser.login();
    backend.accessTokenTtlMs = 15 * 60_000;

    const responses = await Promise.all(
      Array.from({ length: 8 }, () => browser.request('GET', '/api/auth/session')),
    );

    expect(responses.map((r) => r.status)).toEqual(Array(8).fill(200));
    expect(backend.count('/api/auth/refresh')).toBe(1);
    expect((await browser.request('GET', '/api/auth/session')).status).toBe(200);
  });

  it('ends the BFF session when the backend rejects the refresh', async () => {
    backend.accessTokenTtlMs = 30_000;
    const browser = new Browser(baseUrl);
    await browser.login();

    backend.revokeAllSessions(); // for example a password change or a deactivation

    const response = await browser.request('GET', '/api/auth/session');

    expect(response.status).toBe(401);
    expect(backend.count('/api/auth/refresh')).toBe(1);
    expect(browser.cookies.has(SESSION_COOKIE)).toBe(false);
    expect((await browser.request('GET', '/api/auth/session')).status).toBe(401);
    expect(backend.count('/api/auth/refresh')).toBe(1); // the BFF session is gone: no further refresh
  });

  it('logs out: revokes the backend session and clears the cookie', async () => {
    const browser = new Browser(baseUrl);
    await browser.login();
    expect(backend.liveRefreshTokenCount()).toBe(1);

    await browser.csrf();
    const response = await browser.request('POST', '/api/auth/logout');

    expect(response.status).toBe(204);
    expect(browser.cookies.has(SESSION_COOKIE)).toBe(false);
    expect(backend.count('/api/auth/logout')).toBe(1);
    expect(backend.liveRefreshTokenCount()).toBe(0);
    expect((await browser.request('GET', '/api/auth/session')).status).toBe(401);
  });

  it('issues a new session id on every login', async () => {
    const browser = new Browser(baseUrl);
    await browser.login();
    const first = browser.cookies.get(SESSION_COOKIE);
    await browser.login();

    expect(browser.cookies.get(SESSION_COOKIE)).not.toBe(first);
  });

  it('limits login attempts per client', async () => {
    await new Promise<void>((resolve) => server.close(() => resolve()));
    await startBff({ security: { loginRateLimit: { max: 2, windowMs: 60_000 } } });
    const browser = new Browser(baseUrl);

    expect((await browser.login('admin', 'wrong')).status).toBe(401);
    expect((await browser.login('admin', 'wrong')).status).toBe(401);
    const third = await browser.login('admin', 'correct-password');

    expect(third.status).toBe(429);
    expect((await third.json()).code).toBe('TOO_MANY_REQUESTS');
  });

  it('answers 503 when the backend is unreachable, and keeps the correlation id', async () => {
    const browser = new Browser(baseUrl);
    await browser.csrf();
    await backend.stop();

    const correlationId = '0f8fad5b-d9cb-469f-a165-70867728950e';
    const response = await browser.request(
      'POST',
      '/api/auth/login',
      { username: 'admin', password: 'correct-password' },
      { 'X-Correlation-ID': correlationId },
    );

    expect(response.status).toBe(503);
    expect(response.headers.get('X-Correlation-ID')).toBe(correlationId);
    expect((await response.json()).correlationId).toBe(correlationId);
    await backend.start();
  });

  it('page loads always leave a CSRF cookie valid for the current session', async () => {
    const browser = new Browser(baseUrl);

    await browser.request('GET', '/page');
    const anonymousToken = browser.cookies.get('XSRF-TOKEN');
    expect(anonymousToken).toBeDefined();

    await browser.request('GET', '/page');
    expect(browser.lastSetCookies.some((c) => c.startsWith('XSRF-TOKEN='))).toBe(false); // still valid: kept

    await browser.login();
    browser.cookies.set('XSRF-TOKEN', anonymousToken!); // e.g. a stale token after a browser restart
    await browser.request('GET', '/page');
    expect(browser.cookies.get('XSRF-TOKEN')).not.toBe(anonymousToken); // re-issued for the session

    expect((await browser.request('POST', '/api/auth/logout')).status).toBe(204);
  });

  it('serves Swagger UI with the CSRF cookie, and every documented path exists', async () => {
    const browser = new Browser(baseUrl);

    const ui = await browser.request('GET', '/api/docs/');
    expect(ui.status).toBe(200);
    expect(await ui.text()).toContain('swagger-ui');
    expect(browser.cookies.has('XSRF-TOKEN')).toBe(true);

    const init = await browser.request('GET', '/api/docs/swagger-ui-init.js');
    expect(await init.text()).toContain('X-XSRF-TOKEN');

    const doc = (await (await browser.request('GET', '/api/docs/openapi.json')).json()) as {
      paths: Record<string, Record<string, unknown>>;
    };
    for (const [path, operations] of Object.entries(doc.paths)) {
      for (const method of Object.keys(operations)) {
        const response = await fetch(baseUrl + path, { method: method.toUpperCase(), headers: { Origin: ORIGIN } });
        expect(response.status, `${method} ${path}`).not.toBe(404);
      }
    }
  });

  it('does not mount Swagger unless enabled', async () => {
    await new Promise<void>((resolve) => server.close(() => resolve()));
    await startBff({ server: { swaggerEnabled: false } });

    expect((await new Browser(baseUrl).request('GET', '/api/docs/')).status).toBe(404);
  });

  it('validates the login body and returns 404 for unknown BFF routes', async () => {
    const browser = new Browser(baseUrl);
    await browser.csrf();

    expect((await browser.request('POST', '/api/auth/login', { username: '' })).status).toBe(400);
    expect((await browser.request('GET', '/api/unknown')).status).toBe(404);
  });
});
