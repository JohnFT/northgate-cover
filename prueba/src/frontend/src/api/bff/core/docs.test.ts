import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { startBffServer, type RunningBff } from '../testing/bff-server';
import { Browser, ORIGIN } from '../testing/browser';
import { FakeBackend } from '../testing/fake-backend';
import { testConfig } from '../testing/test-config';

describe('BFF Swagger UI and OpenAPI document', () => {
  let backend: FakeBackend;
  let bff: RunningBff;

  beforeEach(async () => {
    backend = new FakeBackend();
    await backend.start();
    bff = await startBffServer(testConfig(backend.url));
  });

  afterEach(async () => {
    await bff.close();
    await backend.stop();
  });

  it('serves Swagger UI with the CSRF cookie', async () => {
    const browser = new Browser(bff.baseUrl);

    const ui = await browser.request('GET', '/api/docs/');
    expect(ui.status).toBe(200);
    expect(await ui.text()).toContain('swagger-ui');
    expect(browser.cookies.has('XSRF-TOKEN')).toBe(true);

    const init = await browser.request('GET', '/api/docs/swagger-ui-init.js');
    expect(await init.text()).toContain('X-XSRF-TOKEN');
  });

  it('documents every module, each documented operation exists, and every $ref resolves', async () => {
    const response = await new Browser(bff.baseUrl).request('GET', '/api/docs/openapi.json');
    const text = await response.text();
    const doc = JSON.parse(text) as {
      tags: { name: string }[];
      paths: Record<string, Record<string, unknown>>;
      components: Record<string, Record<string, unknown>>;
    };

    expect(doc.tags.map((tag) => tag.name)).toEqual([
      'Authentication',
      'Content',
      'Quotations',
      'Policies',
      'Operations',
      'Users',
      'Markets',
    ]);
    for (const [path, operations] of Object.entries(doc.paths)) {
      for (const method of Object.keys(operations)) {
        const routed = await fetch(bff.baseUrl + path, {
          method: method.toUpperCase(),
          headers: { Origin: ORIGIN },
        });
        expect(routed.status, `${method} ${path}`).not.toBe(404);
      }
    }
    for (const [, section, name] of text.matchAll(/"#\/components\/(\w+)\/(\w+)"/g)) {
      expect(doc.components[section]?.[name], `#/components/${section}/${name}`).toBeDefined();
    }
  });

  it('does not mount Swagger unless enabled', async () => {
    await bff.close();
    bff = await startBffServer(testConfig(backend.url, { server: { swaggerEnabled: false } }));

    expect((await new Browser(bff.baseUrl).request('GET', '/api/docs/')).status).toBe(404);
  });
});
