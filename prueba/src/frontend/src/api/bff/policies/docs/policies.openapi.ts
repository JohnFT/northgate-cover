import {
  correlationHeader,
  csrfHeader,
  idempotencyHeader,
  jsonBody,
  jsonResponse,
  problemResponse,
  type OpenApiModuleDocs,
} from '../../core/docs';

const tags = ['Policies'];
const security = [{ sessionCookie: [] }];
const money = { $ref: '#/components/schemas/Money' };
const nullableMoney = { oneOf: [money, { type: 'null' }] };
const uuid = { type: 'string', format: 'uuid' };
const date = { type: 'string', format: 'date' };
const dateTime = { type: 'string', format: 'date-time' };
const integer = { type: 'integer' };
const nullable = (schema: { type: string }) => ({ ...schema, type: [schema.type, 'null'] });
const reason = { type: 'string', minLength: 1, maxLength: 500 };
const policyId = { name: 'id', in: 'path', required: true, schema: uuid };
const asOf = {
  name: 'asOf',
  in: 'query',
  description: 'Business date the status is evaluated for; today when absent',
  schema: date,
};
const page = { name: 'page', in: 'query', schema: { type: 'integer', minimum: 0, default: 0 } };
const size = { name: 'size', in: 'query', schema: { type: 'integer', minimum: 1, maximum: 100 } };
const status = {
  type: 'string',
  enum: ['PENDING', 'ACTIVE', 'CANCELLATION_SCHEDULED', 'CANCELLED', 'EXPIRED'],
};
const businessType = { type: 'string', enum: ['OFFICE', 'RETAIL_SHOP', 'RESTAURANT', 'WORKSHOP'] };
const queryFailures = {
  '400': problemResponse('VALIDATION_ERROR'),
  '401': problemResponse('AUTHENTICATION_FAILED'),
  '403': problemResponse('ACCESS_DENIED'),
};
const command = (
  summary: string,
  permission: string,
  request: string,
  status: '200' | '201',
  result: string,
  simulation = false,
) => ({
  post: {
    tags,
    summary,
    description: simulation
      ? `Requires **${permission}**. Read only.`
      : `Requires **${permission}**. Retry with the same Idempotency-Key and body.`,
    security,
    parameters: [
      policyId,
      ...(result === 'WithdrawEndorsementResult'
        ? [{ name: 'version', in: 'path', required: true, schema: integer }]
        : []),
      ...(simulation ? [] : [idempotencyHeader]),
      csrfHeader,
      correlationHeader,
    ],
    requestBody: jsonBody(request),
    responses: {
      [status]: jsonResponse('Done', result),
      '400': problemResponse('VALIDATION_ERROR (BFF) or the backend validation error'),
      '401': problemResponse('AUTHENTICATION_FAILED'),
      '403': problemResponse('CSRF_REJECTED or ACCESS_DENIED'),
      '404': problemResponse('Policy not found'),
      '409': problemResponse(
        simulation
          ? 'Policy state conflict including ENDORSEMENT_ALREADY_SCHEDULED'
          : 'Backend conflict: ENDORSEMENT_ALREADY_SCHEDULED, ENDORSEMENT_NOT_PENDING, policy state, or Idempotency-Key reused with another body',
      ),
      '503': problemResponse('BACKEND_UNAVAILABLE or SESSION_STORE_UNAVAILABLE'),
    },
  },
});
const pageOf = (item: string) => ({
  type: 'object',
  required: ['content', 'page', 'size', 'totalElements', 'totalPages'],
  properties: {
    content: { type: 'array', items: { $ref: `#/components/schemas/${item}` } },
    page: integer,
    size: integer,
    totalElements: integer,
    totalPages: integer,
  },
});
const object = (properties: Record<string, unknown>) => ({
  type: 'object',
  required: Object.keys(properties),
  properties,
});

/** /api/policies in the OpenAPI document (core/docs.ts). Keep it in step with policies.routes.ts. */
const breakdown = object({
  insuredValue: { type: 'number' },
  basePremium: { type: 'number' },
  riskLoading: { type: 'number' },
  riskLoadingApplied: { type: 'boolean' },
  minimumPremiumAdjustment: { type: 'number' },
  annualPremium: { type: 'number' },
});
export const policiesOpenApi: OpenApiModuleDocs = {
  tags: [{ name: 'Policies', description: 'Search policies, endorse, cancel and withdraw' }],
  paths: {
    '/api/policies': {
      get: {
        tags,
        summary: 'Search policies',
        description:
          'Requires **POLICY_READ**. Newest first. `policyNumber` is exact, `businessName` a ' +
          'case-insensitive prefix. `status=ACTIVE` means in force: it also returns CANCELLATION_SCHEDULED.',
        security,
        parameters: [
          { name: 'status', in: 'query', schema: status },
          { name: 'policyNumber', in: 'query', schema: { type: 'string', maxLength: 100 } },
          { name: 'businessName', in: 'query', schema: { type: 'string', maxLength: 100 } },
          { name: 'businessType', in: 'query', schema: businessType },
          { name: 'quoteId', in: 'query', schema: uuid },
          asOf,
          page,
          size,
          correlationHeader,
        ],
        responses: { '200': jsonResponse('A page of policies', 'PolicyPage'), ...queryFailures },
      },
    },
    '/api/policies/{id}': {
      get: {
        tags,
        summary: 'Get a policy',
        description:
          'Requires **POLICY_READ**. Summary for `asOf`, every version and the latest cancellation. ' +
          'A policy issued moments ago may not be projected yet (404): retry with backoff.',
        security,
        parameters: [policyId, asOf, correlationHeader],
        responses: {
          '200': jsonResponse('The policy', 'PolicyDetails'),
          ...queryFailures,
          '404': problemResponse('POLICY_NOT_FOUND'),
        },
      },
    },
    '/api/policies/{id}/movements': {
      get: {
        tags,
        summary: 'List premium movements',
        description: 'Requires **POLICY_READ**. The immutable ledger, in ledger order.',
        security,
        parameters: [policyId, page, size, correlationHeader],
        responses: {
          '200': jsonResponse('A page of movements', 'PremiumMovementPage'),
          ...queryFailures,
          '404': problemResponse('POLICY_NOT_FOUND'),
        },
      },
    },
    '/api/policies/{id}/endorsements/simulation': command(
      'Simulate endorsements',
      'POLICY_ENDORSE',
      'EndorseSimulationRequest',
      '200',
      'EndorseSimulation',
      true,
    ),
    '/api/policies/{id}/cancel/simulation': command(
      'Simulate cancel',
      'POLICY_CANCEL',
      'CancelSimulationRequest',
      '200',
      'CancelSimulation',
      true,
    ),
    '/api/policies/{id}/endorsements': command(
      'Endorse a policy (new insured value)',
      'POLICY_ENDORSE',
      'EndorsePolicyRequest',
      '201',
      'EndorsePolicyResult',
    ),
    '/api/policies/{id}/cancel': command(
      'Schedule a cancellation',
      'POLICY_CANCEL',
      'CancelPolicyRequest',
      '200',
      'CancelPolicyResult',
    ),
    '/api/policies/{id}/endorsements/{version}/withdraw': command(
      'Withdraw a scheduled endorsement',
      'POLICY_ENDORSE',
      'WithdrawCancellationRequest',
      '200',
      'WithdrawEndorsementResult',
    ),
    '/api/policies/{id}/cancellation/withdraw': command(
      'Withdraw a scheduled cancellation',
      'POLICY_WITHDRAW_CANCELLATION',
      'WithdrawCancellationRequest',
      '200',
      'WithdrawCancellationResult',
    ),
  },
  schemas: {
    PolicySummary: object({
      policyId: uuid,
      policyNumber: { type: 'string', example: 'POL-2027-000123' },
      quoteId: uuid,
      businessName: { type: 'string' },
      businessType,
      status,
      asOf: date,
      coverageStartDate: date,
      coverageEndDate: date,
      currency: { type: 'string', example: 'EUR' },
      currentInsuredValue: nullableMoney,
      currentAnnualPremium: nullableMoney,
      currentVersionNumber: nullable(integer),
      latestVersionNumber: integer,
      netPremium: money,
      scheduledCancellationDate: nullable(date),
      issuedAt: dateTime,
      projectedAggregateVersion: integer,
      projectedAt: dateTime,
    }),
    PolicyVersion: object({
      versionNumber: integer,
      previousVersionNumber: nullable(integer),
      withdrawnAt: nullable(dateTime),
      withdrawnBy: nullable(uuid),
      withdrawalReason: nullable({ type: 'string' }),
      effectiveDate: date,
      insuredValue: money,
      annualPremium: money,
      reason: { type: 'string' },
      aggregateVersion: integer,
      createdAt: dateTime,
      createdBy: uuid,
    }),
    PolicyCancellation: object({
      cancellationId: uuid,
      status: { type: 'string', enum: ['SCHEDULED', 'EFFECTIVE', 'WITHDRAWN'] },
      effectiveDate: date,
      reason: { type: 'string' },
      requestedAt: dateTime,
      requestedBy: uuid,
      withdrawnAt: nullable(dateTime),
      withdrawnBy: nullable(uuid),
      withdrawalReason: nullable({ type: 'string' }),
    }),
    PolicyDetails: object({
      summary: { $ref: '#/components/schemas/PolicySummary' },
      versions: { type: 'array', items: { $ref: '#/components/schemas/PolicyVersion' } },
      latestCancellation: {
        oneOf: [{ $ref: '#/components/schemas/PolicyCancellation' }, { type: 'null' }],
      },
      issueReason: { type: 'string' },
      issuedBy: uuid,
      marketId: { type: 'string' },
      marketVersion: integer,
    }),
    PremiumMovement: object({
      movementId: uuid,
      type: {
        type: 'string',
        enum: [
          'ISSUE',
          'ENDORSEMENT',
          'CANCELLATION',
          'ENDORSEMENT_REVERSAL',
          'CANCELLATION_REVERSAL',
          'ADJUSTMENT',
        ],
      },
      amount: money,
      effectiveDate: date,
      policyVersionNumber: nullable(integer),
      cancellationId: nullable(uuid),
      relatedMovementId: nullable(uuid),
      reason: { type: 'string' },
      aggregateVersion: integer,
      createdAt: dateTime,
      performedBy: uuid,
    }),
    PolicyPage: pageOf('PolicySummary'),
    PremiumMovementPage: pageOf('PremiumMovement'),
    EndorseSimulationRequest: object({
      effectiveDate: date,
      insuredValue: { type: 'number', exclusiveMinimum: 0 },
    }),
    EndorseSimulation: object({
      policyId: uuid,
      effectiveDate: date,
      termStart: date,
      termEnd: date,
      termDays: integer,
      remainingDays: integer,
      currency: { type: 'string' },
      currentInsuredValue: { type: 'number' },
      newInsuredValue: { type: 'number' },
      businessType: { type: 'string' },
      ratePerMille: { type: 'number' },
      minimumPremium: { type: 'number' },
      riskLoadingThreshold: { type: 'number' },
      riskLoadingFactor: { type: 'number' },
      annualPremiumDifference: { type: 'number' },
      currentBreakdown: breakdown,
      newBreakdown: breakdown,
      currentAnnualPremium: { type: 'number' },
      newAnnualPremium: { type: 'number' },
      financialImpact: { type: 'number' },
    }),
    CancelSimulationRequest: object({
      effectiveDate: date,
    }),
    CancelSimulation: object({
      policyId: uuid,
      effectiveDate: date,
      termStart: date,
      termEnd: date,
      termDays: integer,
      remainingDays: integer,
      currency: { type: 'string' },
      annualPremium: { type: 'number' },
      refund: { type: 'number' },
    }),
    EndorsePolicyRequest: object({
      insuredValue: { type: 'number', exclusiveMinimum: 0, example: 300000 },
      effectiveDate: date,
      reason,
    }),
    CancelPolicyRequest: object({ effectiveDate: date, reason }),
    WithdrawCancellationRequest: object({ reason }),
    EndorsePolicyResult: object({
      policyId: uuid,
      policyVersionNumber: integer,
      effectiveDate: date,
      annualPremium: { type: 'number' },
      financialImpact: { type: 'number' },
      currency: { type: 'string' },
      aggregateVersion: integer,
    }),
    CancelPolicyResult: object({
      policyId: uuid,
      cancellationId: uuid,
      status: { type: 'string' },
      effectiveDate: date,
      refund: { type: 'number' },
      financialImpact: { type: 'number' },
      currency: { type: 'string' },
      aggregateVersion: integer,
    }),
    WithdrawEndorsementResult: object({
      policyId: uuid,
      versionNumber: integer,
      status: { type: 'string' },
      endorsementEffectiveDate: date,
      reversalAmount: { type: 'number' },
      financialImpact: { type: 'number' },
      currency: { type: 'string' },
      aggregateVersion: integer,
    }),
    WithdrawCancellationResult: object({
      policyId: uuid,
      cancellationId: uuid,
      status: { type: 'string' },
      cancellationEffectiveDate: date,
      reversalAmount: { type: 'number' },
      financialImpact: { type: 'number' },
      currency: { type: 'string' },
      aggregateVersion: integer,
    }),
  },
};
