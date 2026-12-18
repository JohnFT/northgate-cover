import type { HttpClient } from '../core/http-client';
import { QuotesController } from './controllers/quotes.controller';
import { quotesOpenApi } from './docs/quotes.openapi';
import { quotesRoutes } from './quotes.routes';
import { QuotesRepository } from './repositories/quotes.repository';
import { QuotesService } from './services/quotes.service';

export { QUOTE_PERMISSIONS } from './quotes.routes';
export type { QuotesService } from './services/quotes.service';

/** Wires the quotes module: repository → service → controller → router. */
export function createQuotesModule({ backend }: { backend: HttpClient }) {
  const service = new QuotesService(new QuotesRepository(backend));

  return {
    router: quotesRoutes(new QuotesController(service)),
    service, // for other modules (dashboard, risk review); never the repository
    openApi: quotesOpenApi,
  };
}
