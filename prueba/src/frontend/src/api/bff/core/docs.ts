import { Router, type RequestHandler } from 'express';
import swaggerUi from 'swagger-ui-express';

/*
 * Swagger UI at /api/docs and the OpenAPI document at /api/docs/openapi.json,
 * assembled from each module's fragment (<module>/docs/<module>.openapi.ts).
 * Written by hand: keep the fragments in step with the routes
 * (docs.test.ts checks every documented path). Mounted only when
 * BFF_SWAGGER_ENABLED=true (local development).
 */

/** What a module contributes to the document. */
export interface OpenApiModuleDocs {
  readonly tags: readonly { readonly name: string; readonly description: string }[];
  readonly paths: Readonly<Record<string, unknown>>;
  readonly schemas: Readonly<Record<string, unknown>>;
}

const problem = { $ref: '#/components/schemas/ProblemDetail' };

export const problemResponse = (description: string) => ({
  description,
  content: { 'application/problem+json': { schema: problem } },
});

export const jsonResponse = (description: string, schema: string) => ({
  description,
  content: { 'application/json': { schema: { $ref: `#/components/schemas/${schema}` } } },
});

export const jsonBody = (schema: string) => ({
  required: true,
  content: { 'application/json': { schema: { $ref: `#/components/schemas/${schema}` } } },
});

export const csrfHeader = { $ref: '#/components/parameters/XsrfToken' };
export const correlationHeader = { $ref: '#/components/parameters/CorrelationId' };
export const idempotencyHeader = { $ref: '#/components/parameters/IdempotencyKey' };

/** Components that belong to no module. */
export const sharedComponents = {
  securitySchemes: {
    sessionCookie: {
      type: 'apiKey',
      in: 'cookie',
      name: '__Host-ng_session',
      description:
        'Set by POST /api/auth/login (ng_session on plain-HTTP local development). Sent by the browser.',
    },
  },
  parameters: {
    XsrfToken: {
      name: 'X-XSRF-TOKEN',
      in: 'header',
      required: false,
      description: 'Value of the XSRF-TOKEN cookie. Filled in automatically on this page.',
      schema: { type: 'string' },
    },
    CorrelationId: {
      name: 'X-Correlation-ID',
      in: 'header',
      required: false,
      description: 'Optional UUID, generated when absent and returned in the response.',
      schema: { type: 'string', format: 'uuid' },
    },
    IdempotencyKey: {
      name: 'Idempotency-Key',
      in: 'header',
      required: true,
      description:
        'UUID chosen per command. A retry reuses it unchanged and gets the stored response.',
      schema: { type: 'string', format: 'uuid' },
    },
  },
  schemas: {
    Money: {
      type: 'object',
      required: ['amount', 'currency'],
      properties: { amount: { type: 'number' }, currency: { type: 'string', example: 'EUR' } },
    },
    ProblemDetail: {
      type: 'object',
      required: ['type', 'title', 'status', 'code'],
      properties: {
        type: { type: 'string', format: 'uri' },
        title: { type: 'string' },
        status: { type: 'integer' },
        detail: { type: 'string' },
        instance: { type: 'string' },
        code: { type: 'string', example: 'AUTHENTICATION_FAILED' },
        correlationId: { type: 'string', format: 'uuid' },
        timestamp: { type: 'string', format: 'date-time' },
        errors: {
          type: 'array',
          description: 'Invalid fields (VALIDATION_ERROR only).',
          items: {
            type: 'object',
            required: ['field', 'code', 'message'],
            properties: {
              field: { type: 'string', example: 'insuredValue' },
              code: { type: 'string' },
              message: { type: 'string' },
            },
          },
        },
      },
    },
  },
};

export function openApiDocument(modules: readonly OpenApiModuleDocs[]) {
  return {
    openapi: '3.1.0',
    info: {
      title: 'Northgate Cover BFF',
      version: '1.0.0',
      description: [
        'Backend for Frontend of the Angular application (ADR 0005). The browser only talks to this API.',
        '',
        '* **Session**: `POST /api/auth/login` sets an HttpOnly session cookie. The browser never receives a token.',
        '* **CSRF**: call `GET /api/auth/csrf` first. Every POST, PUT, PATCH and DELETE needs the `X-XSRF-TOKEN` header',
        '  with the `XSRF-TOKEN` cookie value. This page copies it automatically.',
        '* **Errors**: RFC 9457 Problem Details with a stable `code` and `correlationId`.',
      ].join('\n'),
    },
    servers: [{ url: '/', description: 'Same origin' }],
    tags: modules.flatMap((module) => module.tags),
    paths: Object.assign({}, ...modules.map((module) => module.paths)),
    components: {
      ...sharedComponents,
      schemas: Object.assign(
        { ...sharedComponents.schemas },
        ...modules.map((module) => module.schemas),
      ),
    },
  };
}

export function swaggerRoutes(
  modules: readonly OpenApiModuleDocs[],
  ensureCsrfCookie: RequestHandler,
): Router {
  const spec = openApiDocument(modules);
  return Router()
    .get('/openapi.json', (_req, res) => {
      res.json(spec);
    })
    .use(
      '/',
      ensureCsrfCookie,
      swaggerUi.serve,
      swaggerUi.setup(spec, {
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
