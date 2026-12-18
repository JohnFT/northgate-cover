import type { Request } from 'express';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { createBff } from '../..';

import type { PageContent } from '@shared/contracts/content.contract';
import { startBffServer, type RunningBff } from '../../testing/bff-server';
import { Browser } from '../../testing/browser';
import { FakeBackend } from '../../testing/fake-backend';
import { testConfig } from '../../testing/test-config';
import { en } from '../catalogs/en';
import { es } from '../catalogs/es';
import { ContentService } from '../services/content.service';

describe('BFF page content (/api/content)', () => {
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

  async function content(browser: Browser, path: string, headers: Record<string, string> = {}) {
    const response = await browser.request('GET', '/api/content/pages/' + path, undefined, headers);
    return { status: response.status, body: (await response.json()) as PageContent };
  }

  it('serves signed-out pages in the default language, with formats and no permissions', async () => {
    const { status, body } = await content(new Browser(bff.baseUrl), 'login');

    expect(status).toBe(200);
    expect(body.locale).toBe('es');
    expect(body.texts).toEqual(es.pages.login);
    expect(body.common.quoteStatus.OPEN).toBe('Abierta');
    expect(body.format).toEqual({ locale: 'es-ES', currency: 'EUR', timeZone: 'UTC' });
    expect(body.permissions).toEqual({});

    const overview = await content(new Browser(bff.baseUrl), 'overview');
    expect(overview.body.permissions).toEqual({
      readQuotes: false,
      readPolicies: false,
      createQuote: false,
      issuePolicy: false,
    });
  });

  it('chooses the language: ?locale=, then the cookie, then Accept-Language', async () => {
    const browser = new Browser(bff.baseUrl);
    const english = { 'Accept-Language': 'de-DE, en-US;q=0.8, es;q=0.5' };

    expect((await content(browser, 'login', english)).body.texts.heading).toBe(
      en.pages.login.heading,
    );

    browser.cookies.set('ng-locale', 'es');
    expect((await content(browser, 'login', english)).body.locale).toBe('es');
    expect((await content(browser, 'login?locale=en', english)).body.locale).toBe('en');
    // An unknown language is ignored, not an error
    expect((await content(browser, 'login?locale=fr', english)).body.locale).toBe('es');
  });

  it("answers with the signed-in user's permissions", async () => {
    backend.permissions = ['QUOTE_READ', 'POLICY_ISSUE'];
    const browser = new Browser(bff.baseUrl);
    expect((await browser.login()).status).toBe(200);

    const { body } = await content(browser, 'overview?locale=en');

    expect(body.texts.welcome).toBe('Welcome, {name}');
    expect(body.permissions).toEqual({
      readQuotes: true,
      readPolicies: false,
      createQuote: false,
      issuePolicy: true,
    });
    const shell = await content(browser, 'shell');
    expect(shell.body.permissions).toEqual({
      quotes: true,
      policies: false,
      riskReview: true,
      createUser: false,
      markets: false,
    });
  });

  it('hands the server render the language and the same content, without HTTP', async () => {
    const page = createBff(testConfig(backend.url));
    const request = {
      cookies: {},
      query: {},
      path: '/login',
      get: (name: string) => (name.toLowerCase() === 'accept-language' ? 'en' : undefined),
    } as unknown as Request;

    try {
      const context = await page.pageContext(request);

      expect(context.user).toBeNull();
      expect(context.locale).toBe('en');
      const login = await context.content('login', context.locale);
      expect(login.texts).toEqual(en.pages.login);
      expect((await context.content('overview', 'es')).permissions.createQuote).toBe(false);
    } finally {
      await page.close();
    }
  });

  it('rejects unknown pages', async () => {
    const response = await new Browser(bff.baseUrl).request('GET', '/api/content/pages/admin');

    expect(response.status).toBe(400);
  });
});

describe('Content catalogs', () => {
  it('use the same placeholders in every language', () => {
    const placeholders = (value: unknown, path = ''): string[] =>
      typeof value === 'string'
        ? [`${path}=${(value.match(/\{\w+\}/g) ?? []).sort().join(',')}`]
        : Object.entries(value as object).flatMap(([key, child]) =>
            placeholders(child, `${path}.${key}`),
          );

    expect(placeholders(es)).toEqual(placeholders(en));
  });

  it('prefers the most wanted served language in Accept-Language', () => {
    const service = new ContentService({ defaultLocale: 'es', currency: 'EUR' });

    expect(service.resolveLocale(undefined, 'en-GB,en;q=0.9,es;q=0.8')).toBe('en');
    expect(service.resolveLocale(undefined, 'es;q=0.4, en;q=0.6')).toBe('en');
    expect(service.resolveLocale(undefined, 'fr, de')).toBe('es');
    expect(service.resolveLocale(undefined, 'en;q=0')).toBe('es');
    expect(service.resolveLocale('en', 'es')).toBe('en');
  });
});

it('localizes the withdrawal confirmation in both record catalogs', () => {
  expect(en.pages.record.operations.confirmWithdrawal).toBe('Confirm withdrawal');
  expect(es.pages.record.operations.confirmWithdrawal).toBe('Confirmar retiro');
});
