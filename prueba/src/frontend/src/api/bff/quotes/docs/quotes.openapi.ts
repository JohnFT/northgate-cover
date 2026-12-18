import {
  correlationHeader,
  csrfHeader,
  idempotencyHeader,
  jsonBody,
  jsonResponse,
  problemResponse,
  type OpenApiModuleDocs,
} from '../../core/docs';

const tags = ['Quotations'];
const security = [{ sessionCookie: [] }];
const quoteId = {
  name: 'id',
  in: 'path',
  required: true,
  schema: { type: 'string', format: 'uuid' },
};
const commandFailures = {
  '400': problemResponse('VALIDATION_ERROR (BFF) or the backend validation error'),
  '401': problemResponse('AUTHENTICATION_FAILED'),
  '403': problemResponse('CSRF_REJECTED or ACCESS_DENIED'),
  '409': problemResponse(
    'Backend conflict: state transition, or Idempotency-Key reused with another body',
  ),
  '503': problemResponse('BACKEND_UNAVAILABLE or SESSION_STORE_UNAVAILABLE'),
};
const decision = (
  summary: string,
  permission: string,
  ok: string,
  result: string,
  status: '200' | '201',
) => ({
  post: {
    tags,
    summary,
    description: `Requires **${permission}**. Retry with the same Idempotency-Key and body.`,
    security,
    parameters: [quoteId, idempotencyHeader, csrfHeader, correlationHeader],
    requestBody: jsonBody('QuoteDecisionRequest'),
    responses: {
      [status]: jsonResponse(ok, result),
      ...commandFailures,
      '404': problemResponse('Quote not found'),
    },
  },
});
const commandResult = {
  type: 'object',
  required: ['quoteId', 'aggregateVersion'],
  properties: {
    quoteId: { type: 'string', format: 'uuid' },
    aggregateVersion: { type: 'integer' },
  },
};
const reason = { type: 'string', minLength: 1, maxLength: 500 };
const businessType = { type: 'string', enum: ['OFFICE', 'RETAIL_SHOP', 'RESTAURANT', 'WORKSHOP'] };
const status = { type: 'string', enum: ['OPEN', 'ISSUED', 'EXPIRED'] };
const reviewStatus = { type: 'string', enum: ['NOT_REQUIRED', 'PENDING', 'APPROVED', 'REJECTED'] };

/** /api/quotes in the OpenAPI document (core/docs.ts). Keep it in step with quotes.routes.ts. */
export const quotesOpenApi: OpenApiModuleDocs = {
  tags: [{ name: 'Quotations', description: 'Search, create, review quotes and issue policies' }],
  paths: {
    '/api/quotes/markets': {
      get: {
        tags,
        security,
        summary: 'Active markets (QUOTE_CREATE)',
        responses: {
          '200': jsonResponse('Markets', 'QuoteMarkets'),
          '401': commandFailures['401'],
          '403': commandFailures['403'],
        },
      },
    },
    '/api/quotes/simulations': {
      post: {
        tags,
        security,
        summary: 'Simulate quote premiums',
        description: 'Requires **QUOTE_CREATE**. No quote is created.',
        parameters: [csrfHeader, correlationHeader],
        requestBody: jsonBody('QuoteSimulationRequest'),
        responses: {
          '200': jsonResponse('Simulation', 'QuoteSimulation'),
          '400': commandFailures['400'],
          '401': commandFailures['401'],
          '403': commandFailures['403'],
          '503': commandFailures['503'],
        },
      },
    },
    '/api/quotes': {
      get: {
        tags,
        summary: 'Search quotes',
        description:
          'Requires **QUOTE_READ**. Newest first; `businessName` is a case-insensitive prefix.',
        security,
        parameters: [
          { name: 'status', in: 'query', schema: status },
          { name: 'readyToIssue', in: 'query', schema: { type: 'boolean' } },
          {
            name: 'reviewStatus',
            in: 'query',
            description:
              'Repeat or comma-separate values. Completed decisions alone sort by reviewedAt descending.',
            schema: { type: 'array', items: reviewStatus },
          },
          { name: 'businessType', in: 'query', schema: businessType },
          { name: 'businessIdNumber', in: 'query', schema: { type: 'string' } },
          { name: 'businessName', in: 'query', schema: { type: 'string', maxLength: 255 } },
          { name: 'page', in: 'query', schema: { type: 'integer', minimum: 0, default: 0 } },
          { name: 'size', in: 'query', schema: { type: 'integer', minimum: 1, maximum: 100 } },
          correlationHeader,
        ],
        responses: {
          '200': jsonResponse('A page of quotes', 'QuotePage'),
          '400': problemResponse('VALIDATION_ERROR'),
          '401': problemResponse('AUTHENTICATION_FAILED'),
          '403': problemResponse('ACCESS_DENIED'),
        },
      },
      post: {
        tags,
        summary: 'Create a quote',
        description: 'Requires **QUOTE_CREATE**. Retry with the same Idempotency-Key and body.',
        security,
        parameters: [idempotencyHeader, csrfHeader, correlationHeader],
        requestBody: jsonBody('CreateQuoteRequest'),
        responses: { '201': jsonResponse('Created', 'QuoteCommandResult'), ...commandFailures },
      },
    },
    '/api/quotes/{id}': {
      get: {
        tags,
        summary: 'Get a quote',
        description:
          'Requires **QUOTE_READ**. A quote created moments ago may not be projected yet (404): retry with backoff ' +
          'until `projectedAggregateVersion` reaches the version the command returned.',
        security,
        parameters: [quoteId, correlationHeader],
        responses: {
          '200': jsonResponse('The quote', 'QuoteView'),
          '400': problemResponse('VALIDATION_ERROR'),
          '401': problemResponse('AUTHENTICATION_FAILED'),
          '403': problemResponse('ACCESS_DENIED'),
          '404': problemResponse('QUOTE_NOT_FOUND'),
        },
      },
    },
    '/api/quotes/{id}/approve': decision(
      'Approve a quote',
      'QUOTE_APPROVE',
      'Approved',
      'QuoteCommandResult',
      '200',
    ),
    '/api/quotes/{id}/reject': decision(
      'Reject a quote',
      'QUOTE_REJECT',
      'Rejected',
      'QuoteCommandResult',
      '200',
    ),
    '/api/quotes/{id}/issue': decision(
      'Issue the policy',
      'POLICY_ISSUE',
      'Issued',
      'PolicyIssuedResult',
      '201',
    ),
  },
  schemas: {
    QuoteView: {
      type: 'object',
      properties: {
        quoteId: { type: 'string', format: 'uuid' },
        businessIdType: { type: ['string', 'null'] },
        businessIdNumber: { type: ['string', 'null'] },
        businessName: { type: 'string' },
        businessType,
        insuredValue: { $ref: '#/components/schemas/Money' },
        annualPremium: { $ref: '#/components/schemas/Money' },
        status,
        reviewStatus,
        manualReviewRequired: { type: 'boolean' },
        startDate: { type: 'string', format: 'date' },
        createdAt: { type: 'string', format: 'date-time' },
        expiresAt: { type: 'string', format: 'date-time' },
        reviewedAt: { type: ['string', 'null'], format: 'date-time' },
        createdByName: {
          type: ['string', 'null'],
          description: 'Full name of the user who created the quote',
        },
        reviewedByName: {
          type: ['string', 'null'],
          description: 'Full name of the user who approved or rejected the quote',
        },
        reviewReason: {
          type: ['string', 'null'],
          description: 'Reason given with the review decision',
        },
        issuedAt: { type: ['string', 'null'], format: 'date-time' },
        policyId: { type: ['string', 'null'], format: 'uuid' },
        marketId: { type: 'string' },
        marketVersion: { type: 'integer' },
        projectedAggregateVersion: { type: 'integer' },
        projectedAt: { type: 'string', format: 'date-time' },
        evaluatedAt: { type: 'string', format: 'date-time' },
      },
    },
    QuotePage: {
      type: 'object',
      properties: {
        content: { type: 'array', items: { $ref: '#/components/schemas/QuoteView' } },
        page: { type: 'integer' },
        size: { type: 'integer' },
        totalElements: { type: 'integer' },
        totalPages: { type: 'integer' },
      },
    },
    QuoteMarket: {
      type: 'object',
      required: [
        'marketId',
        'marketVersion',
        'currency',
        'minimumInsuredValue',
        'maximumInsuredValue',
        'minimumPremium',
        'riskLoadingThreshold',
        'riskLoadingFactor',
        'manualReviewThreshold',
        'startDateWindowDays',
        'coverageMonths',
        'rates',
      ],
      properties: {
        marketId: { type: 'string' },
        marketVersion: { type: 'integer' },
        currency: { type: 'string' },
        minimumInsuredValue: { type: 'number' },
        maximumInsuredValue: { type: 'number' },
        minimumPremium: { type: 'number' },
        riskLoadingThreshold: { type: 'number' },
        riskLoadingFactor: { type: 'number' },
        manualReviewThreshold: { type: 'number' },
        startDateWindowDays: { type: 'integer' },
        coverageMonths: { type: 'integer' },
        rates: { type: 'object', additionalProperties: { type: 'number' } },
      },
    },
    QuoteMarkets: {
      type: 'object',
      required: ['defaultCurrency', 'markets'],
      properties: {
        defaultCurrency: { type: 'string' },
        markets: { type: 'array', items: { $ref: '#/components/schemas/QuoteMarket' } },
      },
    },
    QuoteSimulationRequest: {
      type: 'object',
      required: ['businessType', 'insuredValues'],
      properties: {
        businessType: businessType,
        currency: { type: 'string' },
        insuredValues: {
          type: 'array',
          minItems: 1,
          maxItems: 20,
          items: { type: 'number', exclusiveMinimum: 0 },
        },
      },
    },
    QuoteSimulationOption: {
      type: 'object',
      required: [
        'insuredValue',
        'basePremium',
        'riskLoading',
        'minimumPremiumAdjustment',
        'annualPremium',
        'riskLoadingApplied',
        'manualReviewRequired',
      ],
      properties: {
        insuredValue: { type: 'number' },
        basePremium: { type: 'number' },
        riskLoading: { type: 'number' },
        minimumPremiumAdjustment: { type: 'number' },
        annualPremium: { type: 'number' },
        riskLoadingApplied: { type: 'boolean' },
        manualReviewRequired: { type: 'boolean' },
      },
    },
    QuoteSimulation: {
      type: 'object',
      required: [
        'marketId',
        'marketVersion',
        'currency',
        'minimumInsuredValue',
        'maximumInsuredValue',
        'minimumPremium',
        'riskLoadingThreshold',
        'riskLoadingFactor',
        'manualReviewThreshold',
        'startDateWindowDays',
        'coverageMonths',
        'options',
      ],
      properties: {
        marketId: { type: 'string' },
        marketVersion: { type: 'integer' },
        currency: { type: 'string' },
        minimumInsuredValue: { type: 'number' },
        maximumInsuredValue: { type: 'number' },
        minimumPremium: { type: 'number' },
        riskLoadingThreshold: { type: 'number' },
        riskLoadingFactor: { type: 'number' },
        manualReviewThreshold: { type: 'number' },
        startDateWindowDays: { type: 'integer' },
        coverageMonths: { type: 'integer' },
        options: { type: 'array', items: { $ref: '#/components/schemas/QuoteSimulationOption' } },
      },
    },
    CreateQuoteRequest: {
      type: 'object',
      required: [
        'businessIdType',
        'businessIdNumber',
        'businessName',
        'businessType',
        'insuredValue',
        'startDate',
        'reason',
      ],
      properties: {
        currency: { type: 'string' },
        businessIdType: { type: 'string', enum: ['NIT', 'VAT', 'EIN', 'OTHER'] },
        businessIdNumber: { type: 'string', maxLength: 20 },
        businessName: { type: 'string', minLength: 1, maxLength: 255, example: 'Trattoria Roma' },
        businessType,
        insuredValue: { type: 'number', exclusiveMinimum: 0, example: 250000 },
        startDate: { type: 'string', format: 'date' },
        validityDays: { type: 'integer', minimum: 1, maximum: 30 },
        reason,
      },
    },
    QuoteDecisionRequest: { type: 'object', required: ['reason'], properties: { reason } },
    QuoteCommandResult: commandResult,
    PolicyIssuedResult: {
      type: 'object',
      required: ['policyId', 'aggregateVersion'],
      properties: {
        policyId: { type: 'string', format: 'uuid' },
        aggregateVersion: { type: 'integer' },
      },
    },
  },
};
