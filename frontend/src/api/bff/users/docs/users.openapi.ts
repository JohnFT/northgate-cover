import {
  correlationHeader,
  csrfHeader,
  idempotencyHeader,
  jsonBody,
  jsonResponse,
  problemResponse,
  type OpenApiModuleDocs,
} from '../../core/docs';

const tags = ['Users'];
const security = [{ sessionCookie: [] }];
const role = { type: 'string', enum: ['AGENT', 'RISK_ANALYST', 'ADMIN'] };

/** /api/users in the OpenAPI document (core/docs.ts). Keep it in step with users.routes.ts. */
export const usersOpenApi: OpenApiModuleDocs = {
  tags: [{ name: 'Users', description: 'User administration: roles and new users' }],
  paths: {
    '/api/users/roles': {
      get: {
        tags,
        summary: 'List the roles',
        description: 'Requires **ROLE_ASSIGN**. Every role and the permissions it grants.',
        security,
        parameters: [correlationHeader],
        responses: {
          '200': {
            description: 'Roles, least to most access',
            content: {
              'application/json': {
                schema: { type: 'array', items: { $ref: '#/components/schemas/RoleView' } },
              },
            },
          },
          '401': problemResponse('AUTHENTICATION_FAILED'),
          '403': problemResponse('ACCESS_DENIED'),
        },
      },
    },
    '/api/users': {
      post: {
        tags,
        summary: 'Create a user',
        description:
          'Requires **USER_CREATE**, **CREDENTIALS_CREATE** and **ROLE_ASSIGN**. The identification ' +
          'number is the initial password: the user signs in with it once, before ' +
          '`initialPasswordExpiresAt`, and must choose a password. Retry with the same ' +
          'Idempotency-Key and body.',
        security,
        parameters: [idempotencyHeader, csrfHeader, correlationHeader],
        requestBody: jsonBody('CreateUserRequest'),
        responses: {
          '201': jsonResponse('Created', 'CreatedUserView'),
          '400': problemResponse('VALIDATION_ERROR (BFF) or the backend validation error'),
          '401': problemResponse('AUTHENTICATION_FAILED'),
          '403': problemResponse('CSRF_REJECTED or ACCESS_DENIED'),
          '409': problemResponse(
            'USER_ALREADY_EXISTS (username, email or identification number in use; not said which), ' +
              'or Idempotency-Key reused with another body',
          ),
          '503': problemResponse('BACKEND_UNAVAILABLE or SESSION_STORE_UNAVAILABLE'),
        },
      },
    },
  },
  schemas: {
    RoleView: {
      type: 'object',
      required: ['role', 'permissions'],
      properties: { role, permissions: { type: 'array', items: { type: 'string' } } },
    },
    CreateUserRequest: {
      type: 'object',
      required: ['username', 'email', 'firstName', 'lastName', 'idNumber', 'roles', 'reason'],
      properties: {
        username: { type: 'string', pattern: '^[A-Za-z0-9._-]{3,100}$' },
        email: { type: 'string', format: 'email', maxLength: 254 },
        firstName: { type: 'string', minLength: 1, maxLength: 100 },
        lastName: { type: 'string', minLength: 1, maxLength: 100 },
        idNumber: {
          type: 'string',
          pattern: '^[A-Za-z0-9-]{4,50}$',
          description: 'Identification number; also the initial password',
        },
        roles: { type: 'array', minItems: 1, items: role },
        reason: { type: 'string', minLength: 1, maxLength: 500 },
      },
    },
    CreatedUserView: {
      type: 'object',
      required: ['userId', 'username', 'email', 'roles', 'initialPasswordExpiresAt'],
      properties: {
        userId: { type: 'string', format: 'uuid' },
        username: { type: 'string' },
        email: { type: 'string' },
        roles: { type: 'array', items: role },
        initialPasswordExpiresAt: { type: 'string', format: 'date-time' },
      },
    },
  },
};
