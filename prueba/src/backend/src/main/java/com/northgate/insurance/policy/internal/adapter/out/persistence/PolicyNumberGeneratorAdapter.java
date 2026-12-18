package com.northgate.insurance.policy.internal.adapter.out.persistence;

import java.time.LocalDate;
import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.policy.internal.application.ports.PolicyNumberGeneratorInterface;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyNumber;

public class PolicyNumberGeneratorAdapter
        implements PolicyNumberGeneratorInterface {

    private static final String NEXT_SEQUENCE_SQL = "SELECT nextval('write_model.policy_number_seq')";

    private final JdbcTemplate jdbcTemplate;

    public PolicyNumberGeneratorAdapter(
            JdbcTemplate jdbcTemplate) {

        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public PolicyNumber generate(LocalDate issuanceDate) {

        Objects.requireNonNull(issuanceDate);

        Long sequence = jdbcTemplate.queryForObject(
                NEXT_SEQUENCE_SQL,
                Long.class);

        if (sequence == null || sequence <= 0) {

            throw new IllegalStateException(
                    "Unable to generate policy number");
        }

        return PolicyNumber.generate(
                issuanceDate.getYear(),
                sequence);
    }
}