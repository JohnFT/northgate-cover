package com.northgate.simple.defaults.repositories;

import org.springframework.stereotype.Repository;

import com.northgate.simple.defaults.config.SimpleProperties;

import jakarta.persistence.EntityManager;

/** POL-YYYY-NNNNNN from the configured sequence (shared with the main backend at runtime). */
@Repository
public class PolicyNumberRepository {

    private final EntityManager entityManager;
    private final String sequence;

    public PolicyNumberRepository(EntityManager entityManager, SimpleProperties properties) {
        this.entityManager = entityManager;
        this.sequence = properties.policyNumberSequence();
        if (!sequence.matches("[a-z_]+(\\.[a-z_]+)?")) {
            throw new IllegalStateException("Invalid simple.policy-number-sequence: " + sequence);
        }
    }

    public String next(int year) {
        Number next = (Number) entityManager.createNativeQuery("SELECT nextval('" + sequence + "')")
                .getSingleResult();
        return "POL-%04d-%06d".formatted(year, next.longValue());
    }
}
