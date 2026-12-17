/**
 * OpenAPI description of the BFF (/api). Written by hand: keep it in step
 * with the module routes (auth.e2e.test.ts checks every documented path).
 */
const problem = { $ref: '#/components/schemas/ProblemDetail' };
const problemResponse = (description: string) => ({
  description,
  content: { 'application/problem+json': { schema: problem } },
});
const csrfHeader = { $ref: '#/components/parameters/XsrfToken' };
const correlationHeader = { $ref: '#/components/parameters/CorrelationId' };

export const openApiDocument = {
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
  tags: [{ name: 'Authentication', description: 'Login, logout and the current session' }],
  paths: {
    '/api/auth/csrf': {
      get: {
        tags: ['Authentication'],
        summary: 'Obtain the CSRF cookie',
        description: 'Sets the readable XSRF-TOKEN cookie, bound to the current session.',
        parameters: [correlationHeader],
        responses: { '204': { description: 'Cookie set' } },
      },
    },
    '/api/auth/login': {
      post: {
        tags: ['Authentication'],
        summary: 'Log in',
        description:
          'Authenticates against the backend and sets the HttpOnly session cookie. Failures are a generic 401 ' +
          '(unknown user, wrong password or locked credentials). Limited to 10 attempts per minute per client.',
        parameters: [csrfHeader, correlationHeader],
        requestBody: {
          required: true,
          content: { 'application/json': { schema: { $ref: '#/components/schemas/LoginRequest' } } },
        },
        responses: {
          '200': {
            description: 'Signed in',
            content: { 'application/json': { schema: { $ref: '#/components/schemas/SessionView' } } },
          },
          '400': problemResponse('VALIDATION_ERROR'),
          '401': problemResponse('AUTHENTICATION_FAILED'),
          '403': problemResponse('CSRF_REJECTED'),
          '429': problemResponse('TOO_MANY_REQUESTS'),
          '503': problemResponse('BACKEND_UNAVAILABLE or SESSION_STORE_UNAVAILABLE'),
        },
      },
    },
    '/api/auth/logout': {
      post: {
        tags: ['Authentication'],
        summary: 'Log out',
        description: 'Ends the BFF and backend sessions and clears the session cookie.',
        parameters: [csrfHeader, correlationHeader],
        responses: {
          '204': { description: 'Signed out' },
          '403': problemResponse('CSRF_REJECTED'),
        },
      },
    },
    '/api/auth/session': {
      get: {
        tags: ['Authentication'],
        summary: 'Current session',
        description: 'The signed-in user with roles and permissions (UI hints; the backend authorizes every call).',
        security: [{ sessionCookie: [] }],
        parameters: [correlationHeader],
        responses: {
          '200': {
            description: 'Signed in',
            content: { 'application/json': { schema: { $ref: '#/components/schemas/SessionView' } } },
          },
          '401': problemResponse('AUTHENTICATION_FAILED'),
        },
      },
    },
  },
  components: {
    securitySchemes: {
      sessionCookie: {
        type: 'apiKey',
        in: 'cookie',
        name: '__Host-ng_session',
        description: 'Set by POST /api/auth/login (ng_session on plain-HTTP local development). Sent by the browser.',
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
    },
    schemas: {
      LoginRequest: {
        type: 'object',
        required: ['username', 'password'],
        properties: {
          username: { type: 'string', maxLength: 100 },
          password: { type: 'string', maxLength: 128, format: 'password' },
        },
      },
      CurrentUser: {
        type: 'object',
        required: ['userId', 'username', 'firstName', 'lastName', 'fullName', 'roles', 'permissions'],
        properties: {
          userId: { type: 'string', format: 'uuid' },
          username: { type: 'string' },
          firstName: { type: 'string' },
          lastName: { type: 'string' },
          fullName: { type: 'string' },
          roles: { type: 'array', items: { type: 'string' }, example: ['AGENT'] },
          permissions: { type: 'array', items: { type: 'string' }, example: ['QUOTE_READ', 'QUOTE_CREATE'] },
        },
      },
      SessionView: {
        type: 'object',
        required: ['user', 'sessionExpiresAt'],
        properties: {
          user: { $ref: '#/components/schemas/CurrentUser' },
          sessionExpiresAt: { type: 'string', format: 'date-time' },
        },
      },
      ProblemDetail: {
        type: 'object',
        required: ['type', 'title', 'status', 'code'],
        properties: {
          type: { type: 'string', format: 'uri' },
          title: { type: 'string' },
          status: { type: 'integer' },
          detail: { type: 'string' },
          code: { type: 'string', example: 'AUTHENTICATION_FAILED' },
          correlationId: { type: 'string', format: 'uuid' },
          timestamp: { type: 'string', format: 'date-time' },
        },
      },
    },
  },
} as const;
