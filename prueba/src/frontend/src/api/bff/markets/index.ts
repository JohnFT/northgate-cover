import type { HttpClient } from '../core/http-client';
import { MarketsController } from './controllers/markets.controller';
import { marketsOpenApi } from './docs/markets.openapi';
import { marketsRoutes } from './markets.routes';
import { MarketsRepository } from './repositories/markets.repository';
import { MarketsService } from './services/markets.service';

export { MARKETS_PERMISSIONS } from './markets.routes';

/** Wires the markets module: repository → service → controller → router. */
export function createMarketsModule({ backend }: { backend: HttpClient }) {
  const service = new MarketsService(new MarketsRepository(backend));

  return {
    router: marketsRoutes(new MarketsController(service)),
    openApi: marketsOpenApi,
  };
}
