import { Router, type RequestHandler } from 'express';
import swaggerUi from 'swagger-ui-express';

import { openApiDocument } from './openapi';

/**
 * Swagger UI at /api/docs and the document at /api/docs/openapi.json.
 * Only mounted when BFF_SWAGGER_ENABLED=true (local development).
 */
export function swaggerRoutes(ensureCsrfCookie: RequestHandler): Router {
  return Router()
    .get('/openapi.json', (_req, res) => {
      res.json(openApiDocument);
    })
    .use(
      '/',
      ensureCsrfCookie,
      swaggerUi.serve,
      swaggerUi.setup(openApiDocument, {
        customSiteTitle: 'Northgate Cover BFF',
        swaggerOptions: {
          persistAuthorization: false,
          displayRequestDuration: true,
          // Same-origin calls carry the session cookie; copy the CSRF cookie
          // into X-XSRF-TOKEN, as Angular does.
          requestInterceptor: (request: { headers: Record<string, string> }) => {
            const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/);
            if (match) {
              request.headers['X-XSRF-TOKEN'] = decodeURIComponent(match[1]);
            }
            return request;
          },
        },
      }),
    );
}
