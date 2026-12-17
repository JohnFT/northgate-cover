import { createNodeRequestHandler, isMainModule } from '@angular/ssr/node';
import { join } from 'node:path';

import { createApi } from './api';

/** Starts the server. The routes and middlewares live in src/api/index.ts. */
const api = createApi({ browserDistFolder: join(import.meta.dirname, '../browser') });

/**
 * Start the server if this module is the main entry point, or it is ran via PM2.
 * The server listens on the port defined by the `PORT` environment variable, or defaults to 4000.
 */
if (isMainModule(import.meta.url) || process.env['pm_id']) {
  const port = process.env['PORT'] || 4000;
  const server = api.app.listen(port, (error) => {
    if (error) {
      throw error;
    }
    console.log(`Node Express server listening on http://localhost:${port}`);
  });

  const shutdown = () => server.close(() => void api.close().finally(() => process.exit(0)));
  process.once('SIGTERM', shutdown);
  process.once('SIGINT', shutdown);
}

/**
 * Request handler used by the Angular CLI (for dev-server and during build) or Firebase Cloud Functions.
 */
export const reqHandler = createNodeRequestHandler(api.app);
