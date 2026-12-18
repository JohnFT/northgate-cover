import cookieParser from 'cookie-parser';
import express from 'express';
import type { Server } from 'node:http';
import type { AddressInfo } from 'node:net';

import { BffConfig, createBff } from '..';
import type { Mailer } from '../core/mailer';

export interface RunningBff {
  readonly baseUrl: string;
  close(): Promise<void>;
}

/** Starts a BFF on a random port, plus /page as a stand-in for an SSR page load. */
export async function startBffServer(
  config: BffConfig,
  overrides: { mailer?: Mailer } = {},
): Promise<RunningBff> {
  const bff = createBff(config, overrides);
  const app = express();
  app.use('/api', bff.router);
  app.get(['/', '/quotes', '/risk-review'], cookieParser(), async (req, res) => {
    res.json(await bff.pageContext(req));
  });
  // The role catalog is a function of the render; resolved here to inspect it
  app.get('/admin/users/new', cookieParser(), async (req, res) => {
    const context = await bff.pageContext(req);
    res.json({ ...context, roles: context.roles ? await context.roles() : null });
  });
  app.get('/page', cookieParser(), (req, res) => {
    bff.ensureCsrfCookie(req, res);
    res.status(200).send('page');
  });
  const server = await new Promise<Server>((resolve) => {
    const started = app.listen(0, '127.0.0.1', () => resolve(started));
  });
  return {
    baseUrl: `http://127.0.0.1:${(server.address() as AddressInfo).port}`,
    async close() {
      await new Promise<void>((resolve) => server.close(() => resolve()));
      await bff.close();
    },
  };
}
