import { randomUUID } from 'node:crypto';

import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { startBffServer, type RunningBff } from '../../testing/bff-server';
import { Browser } from '../../testing/browser';
import { FakeBackend } from '../../testing/fake-backend';
import { testConfig } from '../../testing/test-config';

const ADMIN = ['USER_CREATE', 'CREDENTIALS_CREATE', 'ROLE_ASSIGN'];

const newUser = {
  username: 'claire.v',
  email: 'Claire.V@Example.test',
  firstName: ' Claire ',
  lastName: 'Vermeulen',
  idType: 'CC',
  idNumber: '1020304050',
  role: 'RISK_ANALYST',
};

describe('BFF users (/api/users)', () => {
  let backend: FakeBackend;
  let bff: RunningBff;

  beforeEach(async () => {
    backend = new FakeBackend();
    backend.permissions = ADMIN;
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

  function create(browser: Browser, body: unknown, key: string = randomUUID()) {
    return browser.request('POST', '/api/users', body, { 'Idempotency-Key': key });
  }

  it('lists the roles, least to most access', async () => {
    const browser = await signedIn();
    const response = await browser.request('GET', '/api/users/roles');
    expect(response.status).toBe(200);
    const roles = await response.json();
    expect(roles.map((r: { role: string }) => r.role)).toEqual(['AGENT', 'RISK_ANALYST', 'ADMIN']);
    expect(roles[0].permissions).toContain('QUOTE_CREATE');
  });

  it('creates a user with trimmed fields and one role, forwarding the Idempotency-Key', async () => {
    const browser = await signedIn();
    const key = randomUUID();
    const response = await create(browser, newUser, key);
    expect(response.status).toBe(201);
    expect(response.headers.get('location')).toMatch(/^\/api\/users\/[0-9a-f-]{36}$/);
    const created = await response.json();
    expect(created).toMatchObject({
      username: 'claire.v',
      email: 'claire.v@example.test',
      role: 'RISK_ANALYST',
    });
    expect(created.initialPasswordExpiresAt).toBeTruthy();
    const sent = backend.createdUsers.get('claire.v')!;
    expect(sent['firstName']).toBe('Claire');
    expect(sent['roles']).toEqual(['RISK_ANALYST']);
    expect(sent['idType']).toBe('CC');
    expect(sent).not.toHaveProperty('role');
    expect(backend.requests.at(-1)?.headers.idempotencyKey).toBe(key);
  });

  it('passes the backend conflict on unchanged', async () => {
    const browser = await signedIn();
    expect((await create(browser, newUser)).status).toBe(201);
    const again = await create(browser, { ...newUser, username: 'other' });
    expect(again.status).toBe(409);
    expect((await again.json()).code).toBe('USER_ALREADY_EXISTS');
  });

  it('validates the body and the Idempotency-Key before calling the backend', async () => {
    const browser = await signedIn();
    for (const body of [
      { ...newUser, role: undefined },
      { ...newUser, role: 'ROOT' },
      { ...newUser, role: ['AGENT', 'ADMIN'] },
      { ...newUser, idType: 'DNI' },
      { ...newUser, idType: undefined },
      { ...newUser, email: 'not-an-email' },
      { ...newUser, username: 'a b' },
      { ...newUser, idNumber: '12' },
    ]) {
      const response = await create(browser, body);
      expect(response.status, JSON.stringify(body)).toBe(400);
    }
    expect((await browser.request('POST', '/api/users', newUser)).status).toBe(400);
    expect(backend.createdUsers.size).toBe(0);
  });

  it('requires a session and every permission', async () => {
    expect((await new Browser(bff.baseUrl).request('GET', '/api/users/roles')).status).toBe(401);
    backend.permissions = ['USER_CREATE', 'ROLE_ASSIGN'];
    const browser = await signedIn();
    expect((await create(browser, newUser)).status).toBe(403);
    expect(backend.createdUsers.size).toBe(0);
  });

  it('hands the role catalog to the server render only to who can assign roles', async () => {
    const admin = await signedIn();
    const context = await (await admin.request('GET', '/admin/users/new')).json();
    expect(context.roles).toHaveLength(3);

    backend.permissions = ['QUOTE_READ'];
    const agent = await signedIn();
    expect((await (await agent.request('GET', '/admin/users/new')).json()).roles).toBeNull();
  });
});
