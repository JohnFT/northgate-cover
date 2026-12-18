import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import type { MailMessage } from '../../core/mailer';
import { startBffServer, type RunningBff } from '../../testing/bff-server';
import { Browser } from '../../testing/browser';
import { ADMIN_EMAIL, FakeBackend } from '../../testing/fake-backend';
import { testConfig, TEST_SERVICE_KEY } from '../../testing/test-config';

describe('Forgotten password', () => {
  let backend: FakeBackend;
  let bff: RunningBff;
  let mails: MailMessage[];
  let mailFailure: Error | null;

  async function start(security: Parameters<typeof testConfig>[1]['security'] = {}) {
    bff = await startBffServer(testConfig(backend.url, { security }), {
      mailer: {
        send: async (message) => {
          if (mailFailure) {
            throw mailFailure;
          }
          mails.push(message);
        },
      },
    });
  }

  async function forgot(browser: Browser, login: string): Promise<Response> {
    await browser.csrf();
    return browser.request('POST', '/api/auth/forgot-password', { login });
  }

  /** The background email is sent right after the response. */
  async function sentMail(): Promise<MailMessage> {
    await vi.waitFor(() => expect(mails).toHaveLength(1));
    return mails[0];
  }

  /** The temporary password the BFF generated, once its background call reached the backend. */
  async function issuedPassword(): Promise<string> {
    await vi.waitFor(() => expect(backend.temporaryPasswordRequests).toHaveLength(1));
    return backend.temporaryPasswordRequests[0].temporaryPassword;
  }

  beforeEach(async () => {
    mails = [];
    mailFailure = null;
    backend = new FakeBackend();
    await backend.start();
    await start();
  });

  afterEach(async () => {
    await bff.close();
    await backend.stop();
  });

  it('signs in with the email as well as the username', async () => {
    const byEmail = await new Browser(bff.baseUrl).login(ADMIN_EMAIL.toUpperCase());

    expect(byEmail.status).toBe(200);
    const { user } = await byEmail.json();
    expect(user.email).toBe(ADMIN_EMAIL);
    expect(user.passwordChangeRequired).toBe(false);
  });

  it('emails a generated temporary password through the backend, never to the browser', async () => {
    const response = await forgot(new Browser(bff.baseUrl), 'admin');
    const body = await response.text();

    expect(response.status).toBe(202);
    expect(body).toBe('');

    const mail = await sentMail();
    const [request] = backend.temporaryPasswordRequests;
    expect(request.serviceKey).toBe(TEST_SERVICE_KEY);
    expect(request.login).toBe('admin');
    expect(request.temporaryPassword).toMatch(/^[A-Za-z0-9_-]{24}$/);
    expect(mail.to).toBe(ADMIN_EMAIL);
    expect(mail.text).toContain(request.temporaryPassword);
    expect(mail.html).toContain(request.temporaryPassword);
    expect(mail.text).toContain('http://localhost:4200/login');
  });

  it('answers the same for unknown accounts, and sends nothing', async () => {
    const unknown = await forgot(new Browser(bff.baseUrl), 'nobody@northgate.test');
    expect(unknown.status).toBe(202);
    expect(await unknown.text()).toBe('');

    backend.temporaryPasswordMode = 'none'; // e.g. no email, or asked a minute ago
    expect((await forgot(new Browser(bff.baseUrl), 'admin')).status).toBe(202);

    await vi.waitFor(() => expect(backend.temporaryPasswordRequests).toHaveLength(2));
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(mails).toHaveLength(0);
  });

  it('answers right away, so the response time does not reveal the account', async () => {
    backend.temporaryPasswordDelayMs = 500; // the backend hashes and stores for real accounts

    const started = performance.now();
    const response = await forgot(new Browser(bff.baseUrl), 'admin');
    const elapsed = performance.now() - started;

    expect(response.status).toBe(202);
    expect(elapsed).toBeLessThan(250);
    expect(mails).toHaveLength(0); // still working in the background
    await sentMail();
  });

  it('still answers 202 when the email or the backend fails (and logs it)', async () => {
    const error = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    mailFailure = new Error('SMTP down');

    expect((await forgot(new Browser(bff.baseUrl), 'admin')).status).toBe(202);
    await vi.waitFor(() => expect(error).toHaveBeenCalledTimes(1));

    backend.temporaryPasswordMode = 'fail';
    expect((await forgot(new Browser(bff.baseUrl), 'admin')).status).toBe(202);
    await vi.waitFor(() => expect(error).toHaveBeenCalledTimes(2));
    error.mockRestore();
  });

  it('signing in with the temporary password requires changing it before anything else', async () => {
    await forgot(new Browser(bff.baseUrl), ADMIN_EMAIL);
    const temporary = await issuedPassword();
    await sentMail();

    const browser = new Browser(bff.baseUrl);
    const login = await browser.login('admin', temporary);
    expect(login.status).toBe(200);
    expect((await login.json()).user.passwordChangeRequired).toBe(true);

    // Page loads skip the workspace data: the backend would refuse it
    const page = await (await browser.request('GET', '/')).json();
    expect(page.user.passwordChangeRequired).toBe(true);
    expect(page.dashboard).toBeUndefined();
    expect(backend.requests).toHaveLength(0);

    // The backend refuses everything else; the BFF passes its 403 through
    const blocked = await browser.request('GET', '/api/quotes');
    expect(blocked.status).toBe(403);
    expect((await blocked.json()).code).toBe('PASSWORD_CHANGE_REQUIRED');

    const change = await browser.request('POST', '/api/auth/change-password', {
      currentPassword: temporary,
      newPassword: 'a-brand-new-password',
    });
    expect(change.status).toBe(204);

    const again = new Browser(bff.baseUrl);
    const relogin = await again.login('admin', 'a-brand-new-password');
    expect((await relogin.json()).user.passwordChangeRequired).toBe(false);
    expect((await again.request('GET', '/api/quotes')).status).toBe(200);
  });

  it('needs the CSRF token and a valid body, and is limited per client', async () => {
    const browser = new Browser(bff.baseUrl);
    await browser.csrf();

    const forged = await browser.request(
      'POST',
      '/api/auth/forgot-password',
      { login: 'admin' },
      { 'X-XSRF-TOKEN': 'forged' },
    );
    expect(forged.status).toBe(403);
    expect(
      (await browser.request('POST', '/api/auth/forgot-password', { login: ' ' })).status,
    ).toBe(400);
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(backend.temporaryPasswordRequests).toHaveLength(0);

    await bff.close();
    await start({ loginRateLimit: { max: 2, windowMs: 60_000 } });
    const limited = new Browser(bff.baseUrl);
    expect((await forgot(limited, 'admin')).status).toBe(202);
    expect((await forgot(limited, 'admin')).status).toBe(202);
    expect((await forgot(limited, 'admin')).status).toBe(429);
  });

  it('answers 503 only when no service key is configured (it says nothing about accounts)', async () => {
    await bff.close();
    await start({ serviceKey: undefined });
    expect((await forgot(new Browser(bff.baseUrl), 'admin')).status).toBe(503);
  });
});
