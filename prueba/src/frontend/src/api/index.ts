import cookieParser from 'cookie-parser';
import express, { type Express } from 'express';

import { analyticsHandler, loadAnalyticsConfig } from './analytics';
import { createBff, loadBffConfig } from './bff';
import { ssrHandler } from './ssr/ssr.handler';

export interface ApiOptions {
  /** Folder with the browser build (JS, CSS, assets). */
  readonly browserDistFolder: string;
}

export interface Api {
  readonly app: Express;
  /** Closes connections (Redis) on shutdown. */
  close(): Promise<void>;
}

/**
 * Express configuration: one server, two applications (ADR 0005).
 *
 *   /api/**   → BFF (src/api/bff): the browser's only API; the Spring backend stays private
 *   /analytics.js → optional analytics scripts
 *   anything  → static assets, then Angular SSR (src/api/ssr)
 */
export function createApi(options: ApiOptions): Api {
  const config = loadBffConfig();
  const bff = createBff(config);

  const app = express();
  app.disable('x-powered-by');
  app.set('trust proxy', config.server.trustProxy);
  app.use(cookieParser());

  app.use('/api', bff.router);
  app.get('/analytics.js', analyticsHandler(loadAnalyticsConfig()));

  app.use(
    express.static(options.browserDistFolder, {
      maxAge: '1y',
      index: false,
      redirect: false,
    }),
  );
  app.use(ssrHandler(bff, config.server.allowedHosts));

  return { app, close: () => bff.close() };
}
