package com.northgate.insurance.platform.internal.application.services.idempotency;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.northgate.insurance.platform.internal.application.ports.IdempotencyRepositoryInterface;

/**
 * Removes expired idempotency records in bounded batches.
 *
 * <p>
 * Each batch is a short READ_COMMITTED transaction that deletes at most
 * {@code batchSize} rows with {@code expires_at <= now}, locking them with
 * {@code FOR UPDATE SKIP LOCKED}. Concurrent instances therefore never wait on
 * each other or on a request that is replacing an expired record. Unexpired
 * records are never deleted, so cleanup cannot re-open a key inside its
 * retention period. A run stops after {@value #MAX_BATCHES_PER_RUN} batches;
 * the next run continues.
 */
public class IdempotencyCleanupService {

    private static final Logger LOGGER = LoggerFactory.getLogger(IdempotencyCleanupService.class);

    static final int MAX_BATCHES_PER_RUN = 20;

    private final IdempotencyRepositoryInterface repository;

    private final TransactionTemplate transaction;

    private final Clock clock;

    private final int batchSize;

    public IdempotencyCleanupService(
            IdempotencyRepositoryInterface repository,
            PlatformTransactionManager transactionManager,
            Clock clock,
            int batchSize) {

        this.repository = Objects.requireNonNull(repository);
        this.clock = Objects.requireNonNull(clock);

        if (batchSize < 1) {
            throw new IllegalArgumentException("Batch size must be positive");
        }

        this.batchSize = batchSize;

        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.transaction.setName("idempotency-cleanup");
    }

    /** @return number of records deleted by this run */
    public int purgeExpired() {

        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);

        int total = 0;

        for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {

            Integer deleted = transaction.execute(
                    status -> repository.deleteExpired(now, batchSize));

            int count = deleted == null ? 0 : deleted;

            total += count;

            if (count < batchSize) {
                break;
            }
        }

        if (total > 0) {
            LOGGER.info("Expired idempotency records removed. count={}", total);
        }

        return total;
    }
}
