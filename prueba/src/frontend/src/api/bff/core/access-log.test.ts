import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { startBffServer, type RunningBff } from '../testing/bff-server';
import { Browser } from '../testing/browser';
import { FakeBackend } from '../testing/fake-backend';
import { testConfig } from '../testing/test-config';

/** LOG_FORMAT=json: one JSON line per /api request, for Loki (docs/OBSERVABILITY.md). */
describe('BFF access log', () => {
  let backend: FakeBackend;
  let bff: RunningBff;

  beforeEach(async () => {
    backend = new FakeBackend();
    await backend.start();
    bff = await startBffServer(testConfig(backend.url));
  });

  afterEach(async () => {
    vi.unstubAllEnvs();
    vi.restoreAllMocks();
    await bff.close();
    await backend.stop();
  });

  const accessLines = (log: ReturnType<typeof vi.spyOn>) =>
    log.mock.calls
      .map(([line]) => String(line))
      .filter((line) => line.includes('"name":"northgate-bff"'))
      .map((line) => JSON.parse(line) as Record<string, unknown>);

  it('writes the method, path, status and correlation id as JSON', async () => {
    vi.stubEnv('LOG_FORMAT', 'json');
    const log = vi.spyOn(console, 'log').mockImplementation(() => undefined);
    const correlationId = '7d4f1a3e-2b6c-4d8e-9f01-23456789abcd';

    const response = await new Browser(bff.baseUrl).request('GET', '/api/nope?x=1', undefined, {
      'X-Correlation-ID': correlationId,
    });
    await new Promise((resolve) => setTimeout(resolve, 20));

    expect(response.status).toBe(404);
    expect(accessLines(log)).toContainEqual(
      expect.objectContaining({
        log: { level: 'WARN' },
        http: { request: { method: 'GET' }, response: { status_code: 404 } },
        url: { path: '/api/nope' },
        correlationId,
      }),
    );
  });

  it('stays quiet without LOG_FORMAT=json', async () => {
    vi.stubEnv('LOG_FORMAT', '');
    const log = vi.spyOn(console, 'log').mockImplementation(() => undefined);

    await new Browser(bff.baseUrl).request('GET', '/api/nope');
    await new Promise((resolve) => setTimeout(resolve, 20));

    expect(accessLines(log)).toEqual([]);
  });
});
