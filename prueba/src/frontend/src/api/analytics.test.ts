import type { Request, Response } from 'express';
import { describe, expect, it, vi } from 'vitest';

import { analyticsHandler, analyticsScript, loadAnalyticsConfig } from './analytics';

const websiteId = '12345678-1234-4123-8123-123456789abc';

describe('analytics', () => {
  it('loads nothing for missing or empty settings', () => {
    expect(analyticsScript(loadAnalyticsConfig({}))).toBe('// Analytics disabled.');
    expect(analyticsScript(loadAnalyticsConfig({
      ANALYTICS_UMAMI_WEBSITE_ID: '',
      ANALYTICS_HOTJAR_SITE_ID: '',
    }))).toBe('// Analytics disabled.');
  });

  it('loads only Umami and excludes search and hash', () => {
    const body = analyticsScript(loadAnalyticsConfig({ ANALYTICS_UMAMI_WEBSITE_ID: websiteId }));
    expect(body).toContain('https://cloud.umami.is/script.js');
    expect(body).toContain('script.defer = true');
    expect(body).toContain(`'data-website-id', "${websiteId}"`);
    expect(body).toContain("'data-exclude-search', 'true'");
    expect(body).toContain("'data-exclude-hash', 'true'");
    expect(body).not.toContain('hotjar');
  });

  it('loads only Hotjar', () => {
    const body = analyticsScript(loadAnalyticsConfig({ ANALYTICS_HOTJAR_SITE_ID: '123' }));
    expect(body).toContain('window.hj.q');
    expect(body).toContain('hjid: 123, hjsv: 6');
    expect(body).toContain('https://static.hotjar.com/c/hotjar-123.js?sv=6');
    expect(body).not.toContain('umami');
  });

  it('loads only Contentsquare and tracks Angular navigations', () => {
    const body = analyticsScript(loadAnalyticsConfig({ ANALYTICS_CONTENTSQUARE_TAG_ID: '5328f81ff0d20' }));
    expect(body).toContain('https://t.contentsquare.net/uxa/5328f81ff0d20.js');
    expect(body).toContain("['trackPageview', location.pathname]");
    expect(body).not.toContain('umami');
    expect(body).not.toContain('hotjar');
  });

  it.each([
    ['ANALYTICS_UMAMI_WEBSITE_ID', websiteId + websiteId, 'websiteId'],
    ['ANALYTICS_HOTJAR_SITE_ID', '123x', 'siteId'],
    ['ANALYTICS_CONTENTSQUARE_TAG_ID', 'x.js"', 'tagId'],
  ] as const)('ignores an invalid %s with a warning instead of failing', (key, value, field) => {
    const warn = vi.fn();
    const config = loadAnalyticsConfig({ [key]: value }, warn);
    expect(config[field]).toBeUndefined();
    expect(warn).toHaveBeenCalledWith(expect.stringContaining(key + ' invalid'));
    expect(analyticsScript(config)).toBe('// Analytics disabled.');
  });

  it.each(['http://localhost.example.com', 'bad'])('falls back to Umami Cloud for script URL %s', (value) => {
    const warn = vi.fn();
    const config = loadAnalyticsConfig({ ANALYTICS_UMAMI_SCRIPT_URL: value }, warn);
    expect(config.scriptUrl).toBe('https://cloud.umami.is/script.js');
    expect(warn).toHaveBeenCalledWith(expect.stringContaining('ANALYTICS_UMAMI_SCRIPT_URL invalid'));
  });

  it('trims spaces around the ids', () => {
    expect(loadAnalyticsConfig({ ANALYTICS_UMAMI_WEBSITE_ID: ` ${websiteId} ` }).websiteId).toBe(websiteId);
  });

  it('serves both scripts with JavaScript and cache headers', () => {
    const config = loadAnalyticsConfig({
      ANALYTICS_UMAMI_WEBSITE_ID: websiteId,
      ANALYTICS_UMAMI_SCRIPT_URL: 'http://localhost/script.js',
      ANALYTICS_HOTJAR_SITE_ID: '123',
    });
    const set = vi.fn();
    const send = vi.fn();
    analyticsHandler(config)({} as Request, { set, send } as unknown as Response, vi.fn());
    expect(set).toHaveBeenCalledWith('Content-Type', 'application/javascript; charset=utf-8');
    expect(set).toHaveBeenCalledWith('Cache-Control', 'public, max-age=300');
    expect(send).toHaveBeenCalledWith(expect.stringContaining(config.scriptUrl));
    expect(send).toHaveBeenCalledWith(expect.stringContaining('hotjar-123'));
  });
});
