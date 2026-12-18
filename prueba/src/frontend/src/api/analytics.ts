import type { RequestHandler } from 'express';

interface AnalyticsConfig {
  websiteId?: string;
  scriptUrl: string;
  siteId?: string;
  tagId?: string;
}

/**
 * Reads the analytics ids. An invalid value (e.g. pasted twice) only disables
 * that service and logs a warning: analytics must never take the site down.
 */
export function loadAnalyticsConfig(
  env: NodeJS.ProcessEnv = process.env,
  warn: (message: string) => void = console.warn,
): AnalyticsConfig {
  const read = (name: string, pattern: RegExp, expected: string): string | undefined => {
    const value = env[name]?.trim() || undefined;
    if (value && !pattern.test(value)) {
      warn(`${name} invalid (expected ${expected}): analytics service disabled`);
      return undefined;
    }
    return value;
  };
  const websiteId = read(
    'ANALYTICS_UMAMI_WEBSITE_ID',
    /^[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/i,
    'a UUID',
  );
  const siteId = read('ANALYTICS_HOTJAR_SITE_ID', /^\d+$/, 'digits only');
  // Contentsquare (new Hotjar accounts): the id in t.contentsquare.net/uxa/<id>.js
  const tagId = read('ANALYTICS_CONTENTSQUARE_TAG_ID', /^[\da-f]+$/i, 'a hex id');

  let scriptUrl = env['ANALYTICS_UMAMI_SCRIPT_URL']?.trim() || 'https://cloud.umami.is/script.js';
  const url = URL.parse(scriptUrl);
  if (url?.protocol !== 'https:' && !(url?.protocol === 'http:' && url.hostname === 'localhost')) {
    warn('ANALYTICS_UMAMI_SCRIPT_URL invalid (expected HTTPS or http://localhost): using Umami Cloud');
    scriptUrl = 'https://cloud.umami.is/script.js';
  }
  return { websiteId, scriptUrl, siteId, tagId };
}

export function analyticsScript({ websiteId, scriptUrl, siteId, tagId }: AnalyticsConfig): string {
  const scripts: string[] = [];
  if (websiteId) {
    scripts.push(`{
  const script = document.createElement('script');
  script.defer = true;
  script.src = ${JSON.stringify(scriptUrl)};
  script.setAttribute('data-website-id', ${JSON.stringify(websiteId)});
  script.setAttribute('data-exclude-search', 'true');
  script.setAttribute('data-exclude-hash', 'true');
  document.head.appendChild(script);
}`);
  }
  if (siteId) {
    scripts.push(`{
  window.hj = window.hj || function () {
    (window.hj.q = window.hj.q || []).push(arguments);
  };
  window._hjSettings = { hjid: ${JSON.stringify(Number(siteId))}, hjsv: 6 };
  const script = document.createElement('script');
  script.async = true;
  script.src = ${JSON.stringify('https://static.hotjar.com/c/hotjar-' + siteId + '.js?sv=6')};
  document.head.appendChild(script);
}`);
  }
  if (tagId) {
    // The tag counts the first page load; Angular navigations are sent as
    // artificial pageviews (path only: query strings can carry tokens).
    scripts.push(`{
  window._uxa = window._uxa || [];
  const pushState = history.pushState;
  history.pushState = function (...args) {
    pushState.apply(this, args);
    window._uxa.push(['trackPageview', location.pathname]);
  };
  window.addEventListener('popstate', () => window._uxa.push(['trackPageview', location.pathname]));
  const script = document.createElement('script');
  script.defer = true;
  script.src = ${JSON.stringify('https://t.contentsquare.net/uxa/' + tagId + '.js')};
  document.head.appendChild(script);
}`);
  }
  return scripts.join('\n') || '// Analytics disabled.';
}

export function analyticsHandler(config: AnalyticsConfig): RequestHandler {
  const body = analyticsScript(config);
  return (_req, res) => {
    res.set('Content-Type', 'application/javascript; charset=utf-8');
    res.set('Cache-Control', 'public, max-age=300');
    res.send(body);
  };
}
