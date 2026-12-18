package com.northgate.insurance.platform.api.interfaces;

import java.util.List;

import com.northgate.insurance.platform.api.models.outbox.OutboxMessageSummary;
import com.northgate.insurance.platform.api.models.outbox.OutboxReplayRequest;
import com.northgate.insurance.platform.api.models.outbox.OutboxReplayResult;
import com.northgate.insurance.platform.api.models.outbox.OutboxStatusSummary;

/**
 * Operational access to the transactional outbox. Callers authorize the actor
 * before calling: the platform module cannot depend on identity.
 */
public interface OutboxAdministrationInterface {

    OutboxStatusSummary status();

    /** FAILED messages, oldest first, at most {@code limit}. */
    List<OutboxMessageSummary> findFailed(int limit);

    /**
     * Resets a FAILED message to PENDING and appends an immutable audit record
     * (actor, time, reason, previous attempts and error) in the same
     * transaction.
     *
     * @throws com.northgate.insurance.shared.exceptions.BusinessException with
     *         OUTBOX_MESSAGE_NOT_FAILED if the message does not exist or is
     *         not FAILED (a concurrent replay already reset it, or it was
     *         published), or OUTBOX_MESSAGE_NOT_REPLAYABLE if its route is
     *         audit-only (user and identity events, rows retired by V23)
     */
    OutboxReplayResult replay(OutboxReplayRequest request);
}
