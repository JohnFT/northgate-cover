import type { RequestHandler } from 'express';

interface AnalyticsConfig {
  websiteId?: string;
  scriptUrl: string;
  siteId?: string;
  tagId?: string;
}

export function loadAnalyticsConfig(env: NodeJS.ProcessEnv = process.env): AnalyticsConfig {
  const websiteId = env['ANALYTICS_UMAMI_WEBSITE_ID'] || undefined;
  const scriptUrl = env['ANALYTICS_UMAMI_SCRIPT_URL'] || 'https://cloud.umami.is/script.js';
  const siteId = env['ANALYTICS_HOTJAR_SITE_ID'] || undefined;
  // Contentsquare (new Hotjar accounts): the id in t.contentsquare.net/uxa/<id>.js
  const tagId = env['ANALYTICS_CONTENTSQUARE_TAG_ID'] || undefined;

  if (websiteId && !/^[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/i.test(websiteId)) {
    throw new Error('ANALYTICS_UMAMI_WEBSITE_ID invalid: expected a UUID');
  }
  if (siteId && !/^\d+$/.test(siteId)) {
    throw new Error('ANALYTICS_HOTJAR_SITE_ID invalid: expected digits only');
  }
  if (tagId && !/^[\da-f]+$/i.test(tagId)) {
    throw new Error('ANALYTICS_CONTENTSQUARE_TAG_ID invalid: expected a hex id');
  }
  const url = URL.parse(scriptUrl);
  if (url?.protocol !== 'https:' && !(url?.protocol === 'http:' && url.hostname === 'localhost')) {
    throw new Error('ANALYTICS_UMAMI_SCRIPT_URL invalid: expected HTTPS or http://localhost');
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
