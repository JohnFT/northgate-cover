import type { components } from '../../core/backend-api';
import { withQuery, type HttpClient } from '../../core/http-client';
import type { Caller } from '../../shared/caller';
import type {
  FailedOutboxQuery,
  OperationReasonRequest,
  OutboxMessage,
  OutboxReplayResult,
  OutboxStatus,
  ProjectionCheckpoint,
  RebuildReport,
  StalledAggregate,
  StalledAggregatesQuery,
} from '@shared/contracts/operations.contract';

/**
 * A rebuild replays every recorded event synchronously, far beyond the usual
 * backend timeout. Timing out earlier would answer 503 while the backend keeps
 * rebuilding, so the operator could start it again (409 at best).
 */
export const REBUILD_TIMEOUT_MS = 15 * 60_000;

/**
 * The backend's /api/operations (Bearer token). No Idempotency-Key: a replay
 * of a message that is no longer FAILED answers 409, and one rebuild runs at a
 * time. Backend DTOs stay in this file: everything returned is a browser
 * contract. Backend 4xx Problem Details reach the browser unchanged.
 */
export class OperationsRepository {
  constructor(private readonly backend: HttpClient) {}

  async outboxStatus(caller: Caller): Promise<OutboxStatus> {
    return OperationsMapper.toOutboxStatus(
      await this.backend.get<OutboxStatusDto>(caller, '/api/operations/outbox'),
    );
  }

  async failedMessages(caller: Caller, query: FailedOutboxQuery): Promise<OutboxMessage[]> {
    const path = withQuery('/api/operations/outbox/failed', query);
    const messages = await this.backend.get<OutboxMessageDto[]>(caller, path);
    return messages.map(OperationsMapper.toOutboxMessage);
  }

  async replay(
    caller: Caller,
    eventId: string,
    request: OperationReasonRequest,
  ): Promise<OutboxReplayResult> {
    const path = `/api/operations/outbox/${encodeURIComponent(eventId)}/replay`;
    return OperationsMapper.toReplayResult(
      await this.backend.post<OutboxReplayDto>(caller, path, request),
    );
  }

  async stalledAggregates(
    caller: Caller,
    query: StalledAggregatesQuery,
  ): Promise<StalledAggregate[]> {
    const path = withQuery('/api/operations/projections/stalled', query);
    const stalled = await this.backend.get<StalledAggregateDto[]>(caller, path);
    return stalled.map(OperationsMapper.toStalledAggregate);
  }

  async checkpoints(caller: Caller, aggregateId: string): Promise<ProjectionCheckpoint[]> {
    const path = `/api/operations/projections/checkpoints/${encodeURIComponent(aggregateId)}`;
    const checkpoints = await this.backend.get<CheckpointDto[]>(caller, path);
    return checkpoints.map(OperationsMapper.toCheckpoint);
  }

  async rebuild(caller: Caller, request: OperationReasonRequest): Promise<RebuildReport> {
    const report = await this.backend.post<RebuildReportDto>(
      caller,
      '/api/operations/projections/rebuild',
      request,
      { timeoutMs: REBUILD_TIMEOUT_MS },
    );
    return OperationsMapper.toRebuildReport(report);
  }
}

// Backend DTOs, generated from the backend's OpenAPI (npm run api:generate).
// They never reach the browser: OperationsMapper copies the documented fields only.
type Schemas = components['schemas'];
type OutboxStatusDto = Schemas['OutboxStatusSummary'];
type OutboxMessageDto = Schemas['OutboxMessageSummary'];
type OutboxReplayDto = Schemas['OutboxReplayResult'];
type StalledAggregateDto = Schemas['StalledAggregateSummary'];
type CheckpointDto = Schemas['ProjectionCheckpointSummary'];
type RebuildReportDto = Schemas['RebuildReport'];

/** Backend DTOs → the browser's contracts. Copies only the documented fields. */
const OperationsMapper = {
  toOutboxStatus(dto: OutboxStatusDto): OutboxStatus {
    return {
      pending: dto.pending,
      processing: dto.processing,
      published: dto.published,
      failed: dto.failed,
      oldestUnpublishedOccurredAt: dto.oldestUnpublishedOccurredAt,
      publisherEnabled: dto.publisherEnabled,
    };
  },

  toOutboxMessage(dto: OutboxMessageDto): OutboxMessage {
    return {
      eventId: dto.eventId,
      eventType: dto.eventType,
      routingKey: dto.routingKey,
      schemaVersion: dto.schemaVersion,
      aggregateType: dto.aggregateType,
      aggregateId: dto.aggregateId,
      aggregateVersion: dto.aggregateVersion,
      eventSequence: dto.eventSequence,
      correlationId: dto.correlationId,
      occurredAt: dto.occurredAt,
      attempts: dto.attempts,
      lastError: dto.lastError,
      replayable: dto.replayable,
    };
  },

  toReplayResult(dto: OutboxReplayDto): OutboxReplayResult {
    return {
      eventId: dto.eventId,
      eventType: dto.eventType,
      routingKey: dto.routingKey,
      previousAttempts: dto.previousAttempts,
      previousError: dto.previousError,
      replayedAt: dto.replayedAt,
      auditEventId: dto.auditEventId,
    };
  },

  toStalledAggregate(dto: StalledAggregateDto): StalledAggregate {
    return {
      aggregateId: dto.aggregateId,
      consumer: dto.consumer,
      lastAppliedVersion: dto.lastAppliedVersion,
      lowestStagedVersion: dto.lowestStagedVersion,
      highestStagedVersion: dto.highestStagedVersion,
      stagedEventCount: dto.stagedEventCount,
      oldestStagedAt: dto.oldestStagedAt,
    };
  },

  toCheckpoint(dto: CheckpointDto): ProjectionCheckpoint {
    return {
      aggregateId: dto.aggregateId,
      consumer: dto.consumer,
      lastAppliedVersion: dto.lastAppliedVersion,
      lastAppliedEventId: dto.lastAppliedEventId,
      lastAppliedAt: dto.lastAppliedAt,
    };
  },

  toRebuildReport(dto: RebuildReportDto): RebuildReport {
    return {
      rebuildId: dto.rebuildId,
      startedAt: dto.startedAt,
      finishedAt: dto.finishedAt,
      eventsRead: dto.eventsRead,
      eventsReplayed: dto.eventsReplayed,
      eventsSkipped: dto.eventsSkipped,
      stalledAggregates: dto.stalledAggregates,
    };
  },
};
