import {
  correlationHeader,
  csrfHeader,
  jsonBody,
  problemResponse,
  type OpenApiModuleDocs,
} from '../../core/docs';

const tags = ['Markets'];
const security = [{ sessionCookie: [] }];
const uuid = { type: 'string', format: 'uuid' };
const dateTime = { type: 'string', format: 'date-time' };
const integer = { type: 'integer' };
const number = { type: 'number' };
const string = { type: 'string' };
const nullable = (schema: { type: string }) => ({ ...schema, type: [schema.type, 'null'] });
const ref = (schema: string) => ({ $ref: `#/components/schemas/${schema}` });
const json = (description: string, schema: unknown) => ({
  description,
  content: { 'application/json': { schema } },
});
const listOf = (schema: string) => ({ type: 'array', items: ref(schema) });
const periodId = { name: 'id', in: 'path', required: true, schema: uuid };
const object = (properties: Record<string, unknown>, optional: string[] = []) => ({
  type: 'object',
  required: Object.keys(properties).filter((name) => !optional.includes(name)),
  properties,
});
const commandFailures = {
  '400': problemResponse(
    'VALIDATION_ERROR (BFF), INVALID_MARKET_CONFIGURATION or INVALID_MARKET_ACTIVATION',
  ),
  '401': problemResponse('AUTHENTICATION_FAILED'),
  '403': problemResponse('CSRF_REJECTED or ACCESS_DENIED'),
  '503': problemResponse('BACKEND_UNAVAILABLE or SESSION_STORE_UNAVAILABLE'),
};
const permission = 'Requires **MARKET_MANAGE** (administrators).';
const values = {
  minimumInsuredValue: number,
  maximumInsuredValue: number,
  minimumPremium: number,
  riskLoadingThreshold: number,
  riskLoadingFactor: { type: 'number', minimum: 1, maximum: 5 },
  manualReviewThreshold: number,
  rates: object({ OFFICE: number, RETAIL_SHOP: number, RESTAURANT: number, WORKSHOP: number }),
};

/** /api/markets in the OpenAPI document (core/docs.ts). Keep it in step with markets.routes.ts. */
export const marketsOpenApi: OpenApiModuleDocs = {
  tags: [{ name: 'Markets', description: 'Administrators: rating parameters per currency' }],
  paths: {
    '/api/markets': {
      get: {
        tags,
        summary: 'Market versions and their periods',
        description: `${permission} Every version and every period, with the backend's clock.`,
        security,
        parameters: [correlationHeader],
        responses: {
          '200': json('Versions and periods', ref('MarketsOverview')),
          '401': problemResponse('AUTHENTICATION_FAILED'),
          '403': problemResponse('ACCESS_DENIED'),
        },
      },
    },
    '/api/markets/versions': {
      post: {
        tags,
        summary: 'Create the next version of a market',
        description: `${permission} Versions are immutable: a change is a new version, not in force until a period is scheduled. A market keeps its currency.`,
        security,
        parameters: [csrfHeader, correlationHeader],
        requestBody: jsonBody('CreateMarketVersionRequest'),
        responses: { '201': json('Version created', ref('MarketVersion')), ...commandFailures },
      },
    },
    '/api/markets/periods': {
      post: {
        tags,
        summary: 'Put a version in force for a period',
        description: `${permission} One version per currency at a time. validFrom absent = now, validTo absent = open-ended; with replace, earlier periods of the currency end at validFrom.`,
        security,
        parameters: [csrfHeader, correlationHeader],
        requestBody: jsonBody('ScheduleMarketPeriodRequest'),
        responses: {
          '201': json('Period scheduled', ref('MarketPeriod')),
          ...commandFailures,
          '404': problemResponse('MARKET_VERSION_NOT_FOUND'),
          '409': problemResponse('MARKET_ACTIVATION_OVERLAP'),
        },
      },
    },
    '/api/markets/periods/{id}/end': {
      post: {
        tags,
        summary: 'End a period early',
        description: `${permission} endAt absent = now. A period is only shortened, never into the past.`,
        security,
        parameters: [periodId, csrfHeader, correlationHeader],
        requestBody: jsonBody('EndMarketPeriodRequest'),
        responses: {
          '200': json('Period ended', ref('MarketPeriod')),
          ...commandFailures,
          '404': problemResponse('MARKET_ACTIVATION_NOT_FOUND'),
          '409': problemResponse('MARKET_ACTIVATION_NOT_CHANGEABLE'),
        },
      },
    },
    '/api/markets/periods/{id}': {
      delete: {
        tags,
        summary: 'Cancel a period that has not started',
        description: permission,
        security,
        parameters: [periodId, csrfHeader, correlationHeader],
        responses: {
          '204': { description: 'Period cancelled' },
          ...commandFailures,
          '404': problemResponse('MARKET_ACTIVATION_NOT_FOUND'),
          '409': problemResponse('MARKET_ACTIVATION_NOT_CHANGEABLE: it has already started'),
        },
      },
    },
  },
  schemas: {
    MarketsOverview: object({
      now: dateTime,
      versions: listOf('MarketVersion'),
      periods: listOf('MarketPeriod'),
    }),
    MarketVersion: object({
      marketId: string,
      version: integer,
      currency: string,
      ...values,
      createdAt: dateTime,
      createdBy: nullable(uuid),
    }),
    MarketPeriod: object({
      activationId: uuid,
      marketId: string,
      version: integer,
      currency: string,
      validFrom: dateTime,
      validTo: nullable(dateTime),
      status: { type: 'string', enum: ['SCHEDULED', 'ACTIVE', 'ENDED'] },
      createdAt: dateTime,
      createdBy: nullable(uuid),
      endedAt: nullable(dateTime),
      endedBy: nullable(uuid),
    }),
    CreateMarketVersionRequest: object({
      marketId: { type: 'string', pattern: '^[A-Z][A-Z0-9_]{2,49}$', example: 'EXERCISE_EUR' },
      currency: { type: 'string', pattern: '^[A-Z]{3}$', example: 'EUR' },
      ...values,
    }),
    ScheduleMarketPeriodRequest: object(
      {
        marketId: string,
        version: integer,
        validFrom: dateTime,
        validTo: dateTime,
        replace: { type: 'boolean' },
      },
      ['validFrom', 'validTo', 'replace'],
    ),
    EndMarketPeriodRequest: object({ endAt: dateTime }, ['endAt']),
  },
};
