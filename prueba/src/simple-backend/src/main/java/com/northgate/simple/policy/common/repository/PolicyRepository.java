package com.northgate.simple.policy.common.repository;

import com.northgate.simple.policy.common.entity.Policy;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PolicyRepository extends JpaRepository<Policy, UUID> {

    /**
     * Status, version in force and open cancellation on :today. Native because
     * it needs LATERAL joins; the CASE mirrors PolicyStatusService so the list can
     * be filtered and paged by status in the database.
     */
    String LISTING = """
            SELECT * FROM (
                SELECT p.id, p.policy_number, p.business_name, p.issued_at,
                       c.effective_date AS cancellation_date,
                       v.insured_value AS current_insured_value, v.annual_premium AS current_annual_premium,
                       CASE
                           WHEN :today < p.start_date THEN 'PENDING'
                           WHEN c.effective_date IS NOT NULL AND :today >= c.effective_date THEN 'CANCELLED'
                           WHEN :today > p.end_date THEN 'EXPIRED'
                           WHEN c.effective_date IS NOT NULL THEN 'CANCELLATION_SCHEDULED'
                           ELSE 'ACTIVE'
                       END AS status
                FROM simple.policies p
                LEFT JOIN LATERAL (
                    SELECT effective_date FROM simple.cancellations
                    WHERE policy_id = p.id AND withdrawn_at IS NULL
                    ORDER BY requested_at DESC LIMIT 1) c ON TRUE
                LEFT JOIN LATERAL (
                    SELECT insured_value, annual_premium FROM simple.policy_versions
                    WHERE policy_id = p.id
                    ORDER BY (effective_date <= :today) DESC, version_number DESC LIMIT 1) v ON TRUE
            ) x
            """;

    String FILTER = """
            WHERE (CAST(:status AS TEXT) IS NULL OR status = :status)
              AND (CAST(:policyNumber AS TEXT) IS NULL OR policy_number = :policyNumber)
              AND (CAST(:businessName AS TEXT) IS NULL OR business_name ILIKE :businessName)
            """;

    @Query(value = LISTING + FILTER + " ORDER BY issued_at DESC, id DESC",
            countQuery = "SELECT count(*) FROM (" + LISTING + FILTER + ") counted", nativeQuery = true)
    Page<PolicyListing> searchListings(@Param("today") LocalDate today, @Param("status") String status,
            @Param("policyNumber") String policyNumber, @Param("businessName") String businessNamePrefix,
            Pageable pageable);

    @Query(value = LISTING + " WHERE id = :id", nativeQuery = true)
    Optional<PolicyListing> findListing(@Param("id") UUID id, @Param("today") LocalDate today);
}
