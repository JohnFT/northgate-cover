package com.northgate.insurance.identity.internal.adapter.out.persistence.repositories;

import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.identity.internal.application.ports.AdministratorProtectionRepositoryInterface;
import com.northgate.insurance.user.api.models.UserId;

public class AdministratorProtectionRepositoryAdapter implements AdministratorProtectionRepositoryInterface {

    private final JdbcTemplate jdbcTemplate;

    public AdministratorProtectionRepositoryAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void acquireLock() {
        this.jdbcTemplate.queryForObject("""
                SELECT id
                FROM write_model.administrator_protection
                WHERE id = 1
                FOR UPDATE
                """, Integer.class);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean existsOtherActiveAdministrator(
            UserId userId) {

        Objects.requireNonNull(userId);

        Boolean exists = jdbcTemplate.queryForObject(
                """
                        SELECT EXISTS (
                            SELECT 1
                            FROM write_model.users u
                            INNER JOIN write_model.user_roles ur
                                ON ur.user_id = u.id
                            WHERE u.status = 'ACTIVE'
                                AND ur.role = 'ADMIN'
                                AND u.id <> ?
                        )
                        """,
                Boolean.class,
                userId.value());

        return Boolean.TRUE.equals(exists);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean existsActiveAdministrator() {

        Boolean exists = jdbcTemplate.queryForObject(
                """
                        SELECT EXISTS (
                            SELECT 1
                            FROM write_model.users u
                            INNER JOIN write_model.user_roles ur
                                ON ur.user_id = u.id
                            WHERE u.status = 'ACTIVE'
                                AND ur.role = 'ADMIN'
                        )
                        """,
                Boolean.class);

        return Boolean.TRUE.equals(exists);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean existsAdministratorAccount() {

        Boolean exists = jdbcTemplate.queryForObject(
                """
                        SELECT EXISTS (
                            SELECT 1
                            FROM write_model.user_roles
                            WHERE role = 'ADMIN'
                        )
                        """,
                Boolean.class);

        return Boolean.TRUE.equals(exists);
    }

}
