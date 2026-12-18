import type { HttpClient } from '../core/http-client';
import { PoliciesController } from './controllers/policies.controller';
import { policiesOpenApi } from './docs/policies.openapi';
import { policiesRoutes } from './policies.routes';
import { PoliciesRepository } from './repositories/policies.repository';
import { PoliciesService } from './services/policies.service';

export { POLICY_PERMISSIONS } from './policies.routes';
export type { PoliciesService } from './services/policies.service';

/** Wires the policies module: repository → service → controller → router. */
export function createPoliciesModule({ backend }: { backend: HttpClient }) {
  const service = new PoliciesService(new PoliciesRepository(backend));

  return {
    router: policiesRoutes(new PoliciesController(service)),
    service, // for other modules (dashboard); never the repository
    openApi: policiesOpenApi,
  };
}
