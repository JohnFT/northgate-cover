package com.northgate.insurance.platform.internal.application.services.idempotency;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.northgate.insurance.platform.api.interfaces.IdempotencyExecutorInterface;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyRequest;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyResponse;
import com.northgate.insurance.platform.api.models.idempotency.IdempotencyResult;
import com.northgate.insurance.platform.internal.application.exceptions.IdempotencyClaimConflictException;
import com.northgate.insurance.platform.internal.application.models.idempotency.IdempotencyRecord;
import com.northgate.insurance.platform.internal.application.models.idempotency.IdempotencyScope;
import com.northgate.insurance.platform.internal.application.models.idempotency.RequestFingerprint;
import com.northgate.insurance.platform.internal.application.models.idempotency.StoredResponse;
import com.northgate.insurance.platform.internal.application.ports.IdempotencyRepositoryInterface;
import com.northgate.insurance.platform.internal.application.ports.RequestFingerprintGeneratorInterface;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ConcurrentModificationException;
import com.northgate.insurance.shared.exceptions.ErrorCode;
import com.northgate.insurance.shared.messaging.JsonSerializerInterface;

/**
 * Transactional idempotency executor (ADR 0002).
 *
 * <p>
 * <b>Protocol.</b> Each attempt is one transaction, started here with the
 * isolation the business command requires (the command handler joins it):
 * <ol>
 * <li>Acquire the PostgreSQL transaction-scoped advisory lock of the scope
 * (actor, operation, key), bounded by the lock timeout.</li>
 * <li>Run the current authorization check (also before every replay).</li>
 * <li>Load the completed record of the scope.</li>
 * <li>Unexpired record: same fingerprint → return the stored response; other
 * fingerprint → {@code IDEMPOTENCY_CONFLICT}.</li>
 * <li>Otherwise claim the scope ({@code INSERT … ON CONFLICT DO NOTHING},
 * deleting an expired record first), run the command, serialize the response
 * and complete the claim.</li>
 * <li>Commit; only then is the result returned.</li>
 * </ol>
 *
 * <p>
 * <b>Stale snapshots.</b> Under READ_COMMITTED the lookup after the lock sees
 * every record committed by the previous lock holder. Under REPEATABLE_READ
 * the snapshot is frozen by the lock statement itself, before it waits, so a
 * record committed by the previous holder may be invisible. The claim detects
 * that case: PostgreSQL raises a serialization failure when an
 * {@code ON CONFLICT} insert conflicts with a row invisible to the snapshot.
 * The aborted transaction is rolled back and the whole attempt is retried here,
 * outside any transaction, with a new snapshot that sees the record. Only this
 * claim conflict is retried, a bounded number of times; business exceptions
 * and other concurrency failures propagate unchanged.
 *
 * <p>
 * Nothing is committed independently: no {@code REQUIRES_NEW}. A failed
 * attempt leaves no business change, audit record, Outbox message or
 * idempotency record.
 */
public class IdempotencyExecutor implements IdempotencyExecutorInterface {

    private static final Logger LOGGER = LoggerFactory.getLogger(IdempotencyExecutor.class);

    static final String JSON_CONTENT_TYPE = "application/json";

    private final IdempotencyRepositoryInterface repository;

    private final RequestFingerprintGeneratorInterface fingerprintGenerator;

    private final JsonSerializerInterface jsonSerializer;

    private final PlatformTransactionManager transactionManager;

    private final Clock clock;

    private final Duration retention;

    private final int maxAttempts;

    private final Duration retryBackoff;

    public IdempotencyExecutor(
            IdempotencyRepositoryInterface repository,
            RequestFingerprintGeneratorInterface fingerprintGenerator,
            JsonSerializerInterface jsonSerializer,
            PlatformTransactionManager transactionManager,
            Clock clock,
            Duration retention,
            int maxAttempts,
            Duration retryBackoff) {

        this.repository = Objects.requireNonNull(repository);
        this.fingerprintGenerator = Objects.requireNonNull(fingerprintGenerator);
        this.jsonSerializer = Objects.requireNonNull(jsonSerializer);
        this.transactionManager = Objects.requireNonNull(transactionManager);
        this.clock = Objects.requireNonNull(clock);
        this.retention = Objects.requireNonNull(retention);
        this.retryBackoff = Objects.requireNonNull(retryBackoff);

        if (retention.isNegative() || retention.isZero()) {
            throw new IllegalArgumentException("Retention must be positive");
        }

        if (maxAttempts < 1) {
            throw new IllegalArgumentException("At least one attempt is required");
        }

        this.maxAttempts = maxAttempts;
    }

    @Override
    public IdempotencyResult execute(
            IdempotencyRequest request,
            Supplier<IdempotencyResponse> command) {

        Objects.requireNonNull(request, "Idempotency request is required");
        Objects.requireNonNull(command, "Command is required");

        // The isolation must apply from the first statement, and a retry must
        // start a new transaction; neither is possible inside a caller's
        // transaction.
        if (TransactionSynchronizationManager.isActualTransactionActive()) {

            throw new IllegalStateException(
                    "Idempotent commands must not run inside an existing transaction");
        }

        // 1. Fingerprint (pure computation, outside the transaction)

        var fingerprint = fingerprintGenerator.generate(
                request.operation(),
                request.resourceIdentifiers(),
                request.payload());

        var scope = new IdempotencyScope(
                request.actorId(),
                request.operation(),
                request.key());

        var transaction = new TransactionTemplate(transactionManager);

        transaction.setIsolationLevel(request.isolation().value());

        transaction.setName("idempotent:" + request.operation().code());

        // 2. Bounded retry of whole transactions

        for (int attempt = 1;; attempt++) {

            try {

                return transaction.execute(status -> executeAttempt(
                        request,
                        scope,
                        fingerprint,
                        command));

            } catch (IdempotencyClaimConflictException exception) {

                if (attempt >= maxAttempts) {

                    LOGGER.warn(
                            "Idempotency claim retries exhausted. operation={}, attempts={}",
                            request.operation().code(),
                            attempt);

                    throw new ConcurrentModificationException(
                            "The request could not be completed because of concurrent requests",
                            exception);
                }

                LOGGER.debug(
                        "Idempotency claim conflict; retrying. operation={}, attempt={}",
                        request.operation().code(),
                        attempt);

                pause(attempt);
            }
        }
    }

    private IdempotencyResult executeAttempt(
            IdempotencyRequest request,
            IdempotencyScope scope,
            RequestFingerprint fingerprint,
            Supplier<IdempotencyResponse> command) {

        // 1. Serialize executions of the same scope across instances

        repository.acquireScopeLock(scope);

        // 2. Current authorization, for new executions and replays alike

        request.authorization().run();

        // 3. Timestamps after the lock

        var now = now();

        // 4. Existing record

        var existing = repository.findCompleted(scope);

        if (existing.isPresent() && !existing.get().isExpiredAt(now)) {

            return replay(existing.get(), fingerprint, scope);
        }

        // 5. Claim the scope (detects stale snapshots)

        var recordId = UUID.randomUUID();

        repository.claim(
                recordId,
                scope,
                fingerprint,
                now,
                now.plus(retention),
                existing.isPresent(),
                now);

        // 6. Business command in this transaction

        var response = Objects.requireNonNull(
                command.get(),
                "Idempotent command returned no response");

        // 7. Serialize; a failure rolls the business command back

        var stored = store(response);

        // 8. Complete the claim; committed together with the command

        repository.complete(
                recordId,
                stored,
                now());

        return toResult(stored, false);
    }

    private IdempotencyResult replay(
            IdempotencyRecord record,
            RequestFingerprint fingerprint,
            IdempotencyScope scope) {

        if (!record.matches(fingerprint)) {

            LOGGER.warn(
                    "Idempotency key reused with a different request. operation={}",
                    scope.operation().code());

            throw new BusinessException(
                    ErrorCode.IDEMPOTENCY_CONFLICT,
                    "The idempotency key has already been used for a different request");
        }

        LOGGER.info(
                "Replaying stored idempotent response. operation={}",
                scope.operation().code());

        return toResult(record.response(), true);
    }

    private StoredResponse store(IdempotencyResponse response) {

        var body = response.body() == null
                ? null
                : jsonSerializer.serialize(response.body());

        return new StoredResponse(
                response.status(),
                response.headers(),
                body == null ? null : JSON_CONTENT_TYPE,
                body);
    }

    private static IdempotencyResult toResult(StoredResponse stored, boolean replayed) {

        return new IdempotencyResult(
                stored.status(),
                stored.headers(),
                stored.contentType(),
                stored.body() == null
                        ? null
                        : stored.body().getBytes(StandardCharsets.UTF_8),
                replayed);
    }

    private Instant now() {

        // Matches PostgreSQL TIMESTAMPTZ precision.
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private void pause(int attempt) {

        if (retryBackoff.isZero()) {
            return;
        }

        try {

            Thread.sleep(retryBackoff.multipliedBy(attempt));

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            throw new ConcurrentModificationException(
                    "The request was interrupted",
                    exception);
        }
    }
}
