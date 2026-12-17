package com.northgate.insurance.identity.internal.adapter.out.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.internal.application.ports.RefreshTokenHashRegistryInterface;
import com.northgate.insurance.identity.internal.domain.valueobjects.RefreshTokenHash;

/**
 * Reserves refresh token hashes in {@code write_model.refresh_token_hashes}.
 *
 * <p>
 * {@code ON CONFLICT DO NOTHING} reports a collision as zero affected rows
 * instead of raising a unique violation, which would abort the whole
 * PostgreSQL transaction. When two transactions insert the same hash
 * concurrently, the second waits on the primary key until the first ends and
 * then reports the collision. The statement runs immediately, before
 * Hibernate flushes the session rows whose foreign keys reference the hash.
 */
public class RefreshTokenHashRegistryAdapter
        implements RefreshTokenHashRegistryInterface {

    private final JdbcTemplate jdbcTemplate;

    public RefreshTokenHashRegistryAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean reserve(
            RefreshTokenHash tokenHash,
            Instant reservedAt) {

        Objects.requireNonNull(tokenHash);
        Objects.requireNonNull(reservedAt);

        var inserted = jdbcTemplate.update(
                """
                        INSERT INTO write_model.refresh_token_hashes (
                            token_hash,
                            reserved_at
                        )
                        VALUES (?, ?)
                        ON CONFLICT (token_hash) DO NOTHING
                        """,
                tokenHash.value(),
                OffsetDateTime.ofInstant(reservedAt, ZoneOffset.UTC));

        return inserted == 1;
    }
}
