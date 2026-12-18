package com.northgate.simple.policy.common.repository;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.northgate.simple.policy.common.entity.Policy;

/**
 * Policies and their listing evaluated on a date (":today", the asOf of the
 * API): status, the version in force, the open cancellation and the net premium.
 */
public interface PolicyRepository extends JpaRepository<Policy, UUID> {

    String LISTING = """
            SELECT * FROM (
                SELECT p.id, p.policy_number, p.business_name, p.business_type, p.quote_id, p.issued_at,
                       c.effective_date AS cancellation_date,
                       v.version_number AS current_version_number,
                       v.insured_value AS current_insured_value, v.annual_premium AS current_annual_premium,
                       (SELECT max(version_number) FROM simple.policy_versions
                        WHERE policy_id = p.id) AS latest_version_number,
                       (SELECT coalesce(sum(amount), 0) FROM simple.premium_movements
                        WHERE policy_id = p.id) AS net_premium,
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
                    SELECT version_number, insured_value, annual_premium FROM simple.policy_versions
                    WHERE policy_id = p.id AND withdrawn_at IS NULL AND effective_date <= :today
                    ORDER BY version_number DESC LIMIT 1) v ON TRUE
            ) x
            """;

    String FILTER = """
            WHERE (CAST(:status AS TEXT) IS NULL OR status = :status)
              AND (CAST(:policyNumber AS TEXT) IS NULL OR policy_number = :policyNumber)
              AND (CAST(:businessName AS TEXT) IS NULL OR business_name ILIKE :businessName)
              AND (CAST(:businessType AS TEXT) IS NULL OR business_type = :businessType)
              AND (CAST(:quoteId AS TEXT) IS NULL OR quote_id = CAST(:quoteId AS UUID))
            """;

    @Query(value = LISTING + FILTER + " ORDER BY issued_at DESC, id DESC",
            countQuery = "SELECT count(*) FROM (" + LISTING + FILTER + ") counted", nativeQuery = true)
    Page<PolicyListing> searchListings(@Param("today") LocalDate today, @Param("status") String status,
            @Param("policyNumber") String policyNumber, @Param("businessName") String businessNamePrefix,
            @Param("businessType") String businessType, @Param("quoteId") String quoteId, Pageable pageable);

    @Query(value = LISTING + " WHERE id = :id", nativeQuery = true)
    Optional<PolicyListing> findListing(@Param("id") UUID id, @Param("today") LocalDate today);
}
