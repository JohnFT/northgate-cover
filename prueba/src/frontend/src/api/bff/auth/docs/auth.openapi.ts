import {
  correlationHeader,
  csrfHeader,
  problemResponse,
  type OpenApiModuleDocs,
} from '../../core/docs';

/** /api/auth in the OpenAPI document (core/docs.ts). Keep it in step with auth.routes.ts. */
export const authOpenApi: OpenApiModuleDocs = {
  tags: [
    {
      name: 'Authentication',
      description: 'Login, logout, the current session and password change',
    },
  ],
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
          'Authenticates with the username or the email against the backend and sets the HttpOnly session cookie. ' +
          'Failures are a generic 401 (unknown user, wrong password or locked credentials). Limited to 10 attempts ' +
          'per minute per client. A temporary password from /forgot-password works too: then ' +
          '`user.passwordChangeRequired` is true and every other call answers 403 PASSWORD_CHANGE_REQUIRED until ' +
          'the password is changed.',
        parameters: [csrfHeader, correlationHeader],
        requestBody: {
          required: true,
          content: {
            'application/json': { schema: { $ref: '#/components/schemas/LoginRequest' } },
          },
        },
        responses: {
          '200': {
            description: 'Signed in',
            content: {
              'application/json': { schema: { $ref: '#/components/schemas/SessionView' } },
            },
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
    '/api/auth/change-password': {
      post: {
        tags: ['Authentication'],
        summary: 'Change the password',
        description:
          'Changes the password of the signed-in user. The backend ends **every** session of the user, ' +
          'this one included: the session cookie is cleared and the user signs in again. ' +
          'Limited per client like login.',
        security: [{ sessionCookie: [] }],
        parameters: [csrfHeader, correlationHeader],
        requestBody: {
          required: true,
          content: {
            'application/json': { schema: { $ref: '#/components/schemas/ChangePasswordRequest' } },
          },
        },
        responses: {
          '204': { description: 'Password changed; signed out' },
          '400': problemResponse(
            'VALIDATION_ERROR (BFF), INVALID_PASSWORD (wrong current password), ' +
              'PASSWORD_POLICY_VIOLATION or PASSWORD_REUSE_NOT_ALLOWED',
          ),
          '401': problemResponse('AUTHENTICATION_FAILED'),
          '403': problemResponse('CSRF_REJECTED, CREDENTIALS_LOCKED or USER_INACTIVE'),
          '429': problemResponse('TOO_MANY_REQUESTS'),
          '503': problemResponse('BACKEND_UNAVAILABLE or SESSION_STORE_UNAVAILABLE'),
        },
      },
    },
    '/api/auth/forgot-password': {
      post: {
        tags: ['Authentication'],
        summary: 'Forgotten password',
        description:
          'If the username or email names an active account with an email address, emails it a temporary ' +
          'password valid for 30 minutes (at most one per minute per account). The current password keeps ' +
          'working; signing in with the temporary one requires changing it right away. Always 202, at once, ' +
          'whether or not the account exists (the work continues in the background, so the response time ' +
          'reveals nothing either). Limited per client like login.',
        parameters: [csrfHeader, correlationHeader],
        requestBody: {
          required: true,
          content: {
            'application/json': { schema: { $ref: '#/components/schemas/ForgotPasswordRequest' } },
          },
        },
        responses: {
          '202': { description: 'Accepted; an email is sent if the account exists' },
          '400': problemResponse('VALIDATION_ERROR'),
          '403': problemResponse('CSRF_REJECTED'),
          '429': problemResponse('TOO_MANY_REQUESTS'),
          '503': problemResponse('BACKEND_UNAVAILABLE (no BFF_SERVICE_KEY configured)'),
        },
      },
    },
    '/api/auth/session': {
      get: {
        tags: ['Authentication'],
        summary: 'Current session',
        description:
          'The signed-in user with roles and permissions (UI hints; the backend authorizes every call).',
        security: [{ sessionCookie: [] }],
        parameters: [correlationHeader],
        responses: {
          '200': {
            description: 'Signed in',
            content: {
              'application/json': { schema: { $ref: '#/components/schemas/SessionView' } },
            },
          },
          '401': problemResponse('AUTHENTICATION_FAILED'),
        },
      },
    },
  },
  schemas: {
    LoginRequest: {
      type: 'object',
      required: ['username', 'password'],
      properties: {
        username: { type: 'string', maxLength: 254, description: 'Username or email' },
        password: { type: 'string', maxLength: 128, format: 'password' },
        backend: {
          type: 'string',
          enum: ['current', 'simple'],
          description: 'Backend to sign in to (both serve the same API); the BFF default when omitted',
        },
      },
    },
    ForgotPasswordRequest: {
      type: 'object',
      required: ['login'],
      properties: {
        login: { type: 'string', maxLength: 254, description: 'Username or email' },
      },
    },
    ChangePasswordRequest: {
      type: 'object',
      required: ['currentPassword', 'newPassword'],
      properties: {
        currentPassword: { type: 'string', maxLength: 128, format: 'password' },
        newPassword: { type: 'string', maxLength: 128, format: 'password' },
      },
    },
    CurrentUser: {
      type: 'object',
      required: [
        'userId',
        'username',
        'email',
        'firstName',
        'lastName',
        'fullName',
        'roles',
        'permissions',
        'passwordChangeRequired',
        'backend',
      ],
      properties: {
        backend: {
          type: 'string',
          enum: ['current', 'simple'],
          description: 'Backend of this session; every call goes there',
        },
        userId: { type: 'string', format: 'uuid' },
        username: { type: 'string' },
        email: { type: ['string', 'null'], format: 'email' },
        firstName: { type: 'string' },
        lastName: { type: 'string' },
        fullName: { type: 'string' },
        roles: { type: 'array', items: { type: 'string' }, example: ['AGENT'] },
        permissions: {
          type: 'array',
          items: { type: 'string' },
          example: ['QUOTE_READ', 'QUOTE_CREATE'],
        },
        passwordChangeRequired: {
          type: 'boolean',
          description: 'Signed in with a temporary password: send the user to change it',
        },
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
  },
};
