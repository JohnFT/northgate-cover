/**
 * Contracts between the Angular app and the BFF (/api/operations/*):
 * administrator tools for the outbox and the read model.
 */

/** Response of GET /api/operations/outbox. */
export interface OutboxStatus {
  readonly pending: number;
  readonly processing: number;
  readonly published: number;
  readonly failed: number;
  readonly oldestUnpublishedOccurredAt: string | null;
  /** Whether the answering backend instance runs the publisher. */
  readonly publisherEnabled: boolean;
}

/** A FAILED outbox message: envelope and last error, never the payload. */
export interface OutboxMessage {
  readonly eventId: string;
  readonly eventType: string;
  readonly routingKey: string;
  readonly schemaVersion: number;
  readonly aggregateType: string;
  readonly aggregateId: string;
  readonly aggregateVersion: number;
  readonly eventSequence: number;
  readonly correlationId: string;
  readonly occurredAt: string;
  readonly attempts: number;
  readonly lastError: string | null;
  /** False for audit-only events (user.*, identity.*): replay answers 409. */
  readonly replayable: boolean;
}

/** Query of GET /api/operations/outbox/failed. */
export interface FailedOutboxQuery {
  /** 1 to 200; the backend default (50) when absent. */
  readonly limit?: number;
}

/** Response of POST /api/operations/outbox/{eventId}/replay. */
export interface OutboxReplayResult {
  readonly eventId: string;
  readonly eventType: string;
  readonly routingKey: string;
  readonly previousAttempts: number;
  readonly previousError: string | null;
  readonly replayedAt: string;
  readonly auditEventId: string;
}

/** An aggregate whose staged events wait for a missing version or sequence. */
export interface StalledAggregate {
  readonly aggregateId: string;
  readonly consumer: string;
  readonly lastAppliedVersion: number;
  readonly lowestStagedVersion: number;
  readonly highestStagedVersion: number;
  readonly stagedEventCount: number;
  readonly oldestStagedAt: string;
}

/** Query of GET /api/operations/projections/stalled. */
export interface StalledAggregatesQuery {
  /** 1 to 500; the backend default (50) when absent. */
  readonly limit?: number;
}

/** Last fully applied version of one aggregate in one projection. */
export interface ProjectionCheckpoint {
  readonly aggregateId: string;
  readonly consumer: string;
  readonly lastAppliedVersion: number;
  readonly lastAppliedEventId: string | null;
  readonly lastAppliedAt: string | null;
}

/** Response of POST /api/operations/projections/rebuild. */
export interface RebuildReport {
  readonly rebuildId: string;
  readonly startedAt: string;
  readonly finishedAt: string;
  readonly eventsRead: number;
  readonly eventsReplayed: number;
  readonly eventsSkipped: number;
  readonly stalledAggregates: number;
}

/** Body of replay and rebuild: the operator's justification, audited. */
export interface OperationReasonRequest {
  readonly reason: string;
}
