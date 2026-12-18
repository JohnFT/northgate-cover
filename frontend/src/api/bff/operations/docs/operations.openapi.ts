import {
  correlationHeader,
  csrfHeader,
  jsonBody,
  problemResponse,
  type OpenApiModuleDocs,
} from '../../core/docs';

const tags = ['Operations'];
const security = [{ sessionCookie: [] }];
const uuid = { type: 'string', format: 'uuid' };
const dateTime = { type: 'string', format: 'date-time' };
const integer = { type: 'integer' };
const string = { type: 'string' };
const nullable = (schema: { type: string }) => ({ ...schema, type: [schema.type, 'null'] });
const ref = (schema: string) => ({ $ref: `#/components/schemas/${schema}` });
const json = (description: string, schema: unknown) => ({
  description,
  content: { 'application/json': { schema } },
});
const listOf = (schema: string) => ({ type: 'array', items: ref(schema) });
const limit = (max: number) => ({
  name: 'limit',
  in: 'query',
  description: `1 to ${max}; 50 when absent`,
  schema: { type: 'integer', minimum: 1, maximum: max },
});
const idParam = (name: string) => ({ name, in: 'path', required: true, schema: uuid });
const queryFailures = {
  '400': problemResponse('VALIDATION_ERROR'),
  '401': problemResponse('AUTHENTICATION_FAILED'),
  '403': problemResponse('ACCESS_DENIED'),
};
const commandFailures = {
  '400': problemResponse('VALIDATION_ERROR (BFF) or the backend validation error'),
  '401': problemResponse('AUTHENTICATION_FAILED'),
  '403': problemResponse('CSRF_REJECTED or ACCESS_DENIED'),
  '503': problemResponse('BACKEND_UNAVAILABLE or SESSION_STORE_UNAVAILABLE'),
};
const object = (properties: Record<string, unknown>) => ({
  type: 'object',
  required: Object.keys(properties),
  properties,
});

/** /api/operations in the OpenAPI document (core/docs.ts). Keep it in step with operations.routes.ts. */
export const operationsOpenApi: OpenApiModuleDocs = {
  tags: [{ name: 'Operations', description: 'Administrators: outbox and read model' }],
  paths: {
    '/api/operations/outbox': {
      get: {
        tags,
        summary: 'Outbox status',
        description:
          'Requires **OUTBOX_READ**. Counts by status and age of the oldest unpublished message.',
        security,
        parameters: [correlationHeader],
        responses: { '200': json('Outbox status', ref('OutboxStatus')), ...queryFailures },
      },
    },
    '/api/operations/outbox/failed': {
      get: {
        tags,
        summary: 'List FAILED messages',
        description:
          'Requires **OUTBOX_READ**. Envelope and last error, oldest first; never the payload.',
        security,
        parameters: [limit(200), correlationHeader],
        responses: { '200': json('Failed messages', listOf('OutboxMessage')), ...queryFailures },
      },
    },
    '/api/operations/outbox/{eventId}/replay': {
      post: {
        tags,
        summary: 'Replay a FAILED message',
        description:
          'Requires **OUTBOX_REPLAY**. Back to PENDING with a fresh attempt budget; audited. No ' +
          'Idempotency-Key: a message that is no longer FAILED answers 409 OUTBOX_MESSAGE_NOT_FAILED.',
        security,
        parameters: [idParam('eventId'), csrfHeader, correlationHeader],
        requestBody: jsonBody('OperationReasonRequest'),
        responses: {
          '200': json('Replayed', ref('OutboxReplayResult')),
          ...commandFailures,
          '409': problemResponse('OUTBOX_MESSAGE_NOT_FAILED or OUTBOX_MESSAGE_NOT_REPLAYABLE'),
        },
      },
    },
    '/api/operations/projections/stalled': {
      get: {
        tags,
        summary: 'List stalled aggregates',
        description:
          'Requires **PROJECTION_ADMINISTER**. Aggregates whose staged events wait for a missing version.',
        security,
        parameters: [limit(500), correlationHeader],
        responses: {
          '200': json('Stalled aggregates, oldest first', listOf('StalledAggregate')),
          ...queryFailures,
        },
      },
    },
    '/api/operations/projections/checkpoints/{aggregateId}': {
      get: {
        tags,
        summary: 'Projection checkpoints of an aggregate',
        description: 'Requires **PROJECTION_ADMINISTER**. Empty when never projected.',
        security,
        parameters: [idParam('aggregateId'), correlationHeader],
        responses: {
          '200': json('Checkpoints', listOf('ProjectionCheckpoint')),
          ...queryFailures,
        },
      },
    },
    '/api/operations/projections/rebuild': {
      post: {
        tags,
        summary: 'Rebuild the read model',
        description:
          'Requires **PROJECTION_ADMINISTER**. **Destructive**: truncates the read model and replays ' +
          'every recorded event. Synchronous (the BFF waits up to 15 minutes); audited. One at a time.',
        security,
        parameters: [csrfHeader, correlationHeader],
        requestBody: jsonBody('OperationReasonRequest'),
        responses: {
          '200': json('Rebuild report', ref('RebuildReport')),
          ...commandFailures,
          '409': problemResponse('CONCURRENT_MODIFICATION: a rebuild is already running'),
        },
      },
    },
  },
  schemas: {
    OutboxStatus: object({
      pending: integer,
      processing: integer,
      published: integer,
      failed: integer,
      oldestUnpublishedOccurredAt: nullable(dateTime),
      publisherEnabled: { type: 'boolean' },
    }),
    OutboxMessage: object({
      eventId: uuid,
      eventType: string,
      routingKey: string,
      schemaVersion: integer,
      aggregateType: string,
      aggregateId: uuid,
      aggregateVersion: integer,
      eventSequence: integer,
      correlationId: uuid,
      occurredAt: dateTime,
      attempts: integer,
      lastError: nullable(string),
      replayable: { type: 'boolean' },
    }),
    OutboxReplayResult: object({
      eventId: uuid,
      eventType: string,
      routingKey: string,
      previousAttempts: integer,
      previousError: nullable(string),
      replayedAt: dateTime,
      auditEventId: uuid,
    }),
    StalledAggregate: object({
      aggregateId: uuid,
      consumer: string,
      lastAppliedVersion: integer,
      lowestStagedVersion: integer,
      highestStagedVersion: integer,
      stagedEventCount: integer,
      oldestStagedAt: dateTime,
    }),
    ProjectionCheckpoint: object({
      aggregateId: uuid,
      consumer: string,
      lastAppliedVersion: integer,
      lastAppliedEventId: nullable(uuid),
      lastAppliedAt: nullable(dateTime),
    }),
    RebuildReport: object({
      rebuildId: uuid,
      startedAt: dateTime,
      finishedAt: dateTime,
      eventsRead: integer,
      eventsReplayed: integer,
      eventsSkipped: integer,
      stalledAggregates: integer,
    }),
    OperationReasonRequest: object({
      reason: {
        type: 'string',
        minLength: 1,
        maxLength: 500,
        example: 'Queue binding corrected in change CHG-1234; republishing',
      },
    }),
  },
};
