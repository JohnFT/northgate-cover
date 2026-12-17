import { randomUUID } from 'node:crypto';

import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { startBffServer, type RunningBff } from '../../testing/bff-server';
import { Browser } from '../../testing/browser';
import { FakeBackend } from '../../testing/fake-backend';
import { testConfig } from '../../testing/test-config';

const ADMIN_PERMISSIONS = ['OUTBOX_READ', 'OUTBOX_REPLAY', 'PROJECTION_ADMINISTER'];

describe('BFF operations (/api/operations)', () => {
  let backend: FakeBackend;
  let bff: RunningBff;

  beforeEach(async () => {
    backend = new FakeBackend();
    backend.permissions = ADMIN_PERMISSIONS;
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

  it('requires a session and the permission of each endpoint', async () => {
    expect((await new Browser(bff.baseUrl).request('GET', '/api/operations/outbox')).status).toBe(
      401,
    );

    backend.permissions = ['OUTBOX_READ'];
    const reader = await signedIn();

    expect((await reader.request('GET', '/api/operations/outbox')).status).toBe(200);
    expect((await reader.request('GET', '/api/operations/projections/stalled')).status).toBe(403);
    const replay = await reader.request('POST', `/api/operations/outbox/${randomUUID()}/replay`, {
      reason: 'Republish',
    });
    expect(replay.status).toBe(403);
    expect(backend.requests).toHaveLength(1);
  });

  it('reads the outbox: documented fields only, never the payload', async () => {
    backend.addFailedMessage();
    backend.addFailedMessage();
    const browser = await signedIn();

    const status = await browser.request('GET', '/api/operations/outbox');
    const statusText = await status.text();
    expect(JSON.parse(statusText)).toMatchObject({ failed: 2, publisherEnabled: true });
    expect(statusText).not.toContain('internalNote');

    const failed = await browser.request('GET', '/api/operations/outbox/failed?limit=1');
    const failedText = await failed.text();
    expect(JSON.parse(failedText)).toHaveLength(1);
    expect(failedText).not.toContain('never published');
    expect(backend.requests.at(-1)!.path).toBe('/api/operations/outbox/failed?limit=1');

    expect((await browser.request('GET', '/api/operations/outbox/failed?limit=201')).status).toBe(
      400,
    );
  });

  it('replays a FAILED message without an Idempotency-Key; a second replay is a 409', async () => {
    const message = backend.addFailedMessage();
    const browser = await signedIn();
    const path = `/api/operations/outbox/${message['eventId']}/replay`;

    expect((await browser.request('POST', path, { reason: ' ' })).status).toBe(400);

    const replayed = await browser.request('POST', path, { reason: 'Binding fixed (CHG-1234)' });
    expect(replayed.status).toBe(200);
    expect(await replayed.json()).toMatchObject({
      eventId: message['eventId'],
      previousAttempts: 10,
    });

    const again = await browser.request('POST', path, { reason: 'Twice' });
    expect(again.status).toBe(409);
    expect((await again.json()).code).toBe('OUTBOX_MESSAGE_NOT_FAILED');
  });

  it('lists stalled aggregates and checkpoints; validates the ids', async () => {
    const browser = await signedIn();
    const aggregateId = randomUUID();

    const stalled = await browser.request('GET', '/api/operations/projections/stalled?limit=500');
    expect((await stalled.json())[0].consumer).toBe('policy-read-model');

    const checkpoints = await browser.request(
      'GET',
      `/api/operations/projections/checkpoints/${aggregateId.toUpperCase()}`,
    );
    expect((await checkpoints.json())[0].aggregateId).toBe(aggregateId);

    expect(
      (await browser.request('GET', '/api/operations/projections/checkpoints/nope')).status,
    ).toBe(400);
  });

  it('waits for a rebuild longer than the usual backend timeout', async () => {
    backend.rebuildDelayMs = 2_200; // the test config's backend timeout is 2 s
    const browser = await signedIn();

    const rebuilt = await browser.request('POST', '/api/operations/projections/rebuild', {
      reason: 'Read model corrupted by a bad migration',
    });

    expect(rebuilt.status).toBe(200);
    expect(await rebuilt.json()).toMatchObject({ eventsRead: 120, eventsReplayed: 118 });
  });
});
