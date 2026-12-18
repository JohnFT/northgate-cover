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
import type { OperationsRepository } from '../repositories/operations.repository';

/** Administrator use cases for the outbox and the read model; one backend call each. */
export class OperationsService {
  constructor(private readonly operations: OperationsRepository) {}

  outboxStatus(caller: Caller): Promise<OutboxStatus> {
    return this.operations.outboxStatus(caller);
  }

  failedMessages(caller: Caller, query: FailedOutboxQuery): Promise<OutboxMessage[]> {
    return this.operations.failedMessages(caller, query);
  }

  replay(
    caller: Caller,
    eventId: string,
    request: OperationReasonRequest,
  ): Promise<OutboxReplayResult> {
    return this.operations.replay(caller, eventId, request);
  }

  stalledAggregates(caller: Caller, query: StalledAggregatesQuery): Promise<StalledAggregate[]> {
    return this.operations.stalledAggregates(caller, query);
  }

  checkpoints(caller: Caller, aggregateId: string): Promise<ProjectionCheckpoint[]> {
    return this.operations.checkpoints(caller, aggregateId);
  }

  rebuild(caller: Caller, request: OperationReasonRequest): Promise<RebuildReport> {
    return this.operations.rebuild(caller, request);
  }
}
