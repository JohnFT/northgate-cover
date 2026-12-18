import type { HttpClient } from '../core/http-client';
import { OperationsController } from './controllers/operations.controller';
import { operationsOpenApi } from './docs/operations.openapi';
import { operationsRoutes } from './operations.routes';
import { OperationsRepository } from './repositories/operations.repository';
import { OperationsService } from './services/operations.service';

export { OPERATIONS_PERMISSIONS } from './operations.routes';

/** Wires the operations module: repository → service → controller → router. */
export function createOperationsModule({ backend }: { backend: HttpClient }) {
  const service = new OperationsService(new OperationsRepository(backend));

  return {
    router: operationsRoutes(new OperationsController(service)),
    openApi: operationsOpenApi,
  };
}
