package com.northgate.insurance.projection.internal.adapter.out.persistence;

import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.likePrefix;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.requireTransaction;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.timestamp;

import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import com.northgate.insurance.projection.internal.adapter.out.persistence.entities.PolicyDetailsEntity;
import com.northgate.insurance.projection.internal.adapter.out.persistence.entities.PolicySummaryEntity;
import com.northgate.insurance.projection.internal.adapter.out.persistence.entities.PolicyVersionEntity;
import com.northgate.insurance.projection.internal.adapter.out.persistence.entities.PremiumMovementEntity;
import com.northgate.insurance.projection.internal.adapter.out.persistence.mappers.PolicyEntityMapper;
import com.northgate.insurance.projection.internal.application.exceptions.ProjectionIntegrityException;
import com.northgate.insurance.projection.internal.application.models.PageQuery;
import com.northgate.insurance.projection.internal.application.models.ProjectionPage;
import com.northgate.insurance.projection.internal.application.models.policy.CancellationChange;
import com.northgate.insurance.projection.internal.application.models.policy.IssuedPolicyProjection;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyDetails;
import com.northgate.insurance.projection.internal.application.models.policy.PolicySearchCriteria;
import com.northgate.insurance.projection.internal.application.models.policy.PolicySummary;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyVersionChange;
import com.northgate.insurance.projection.internal.application.models.policy.PolicyVersionRecord;
import com.northgate.insurance.projection.internal.application.models.policy.PremiumMovementRecord;
import com.northgate.insurance.projection.internal.application.ports.PolicyProjectionRepositoryInterface;
import com.northgate.insurance.projection.internal.application.ports.PolicyQueryRepositoryInterface;

/**
 * Policy read model: {@code policy_summary}, {@code policy_details},
 * {@code policy_version_view} and {@code premium_movement_view}.
 *
 * <p>
 * Every version is written by one method call inside the projection
 * transaction. Updates of the summary and details rows are guarded by the
 * previous aggregate version, so a version is never applied twice or out of
 * order, and by the stored cancellation state, so a withdrawal can only
 * follow the matching scheduled cancellation. History rows are insert-only
 * (database triggers reject UPDATE and DELETE).
 */
public class PolicyReadModelRepositoryAdapter
        implements PolicyProjectionRepositoryInterface, PolicyQueryRepositoryInterface {

    private static final String SUMMARY_COLUMNS = """
            policy_id, policy_number, quote_id, business_name, business_type,
            start_date, end_date, currency, latest_version_number, net_premium,
            cancellation_effective_date, issued_at, aggregate_version,
            last_event_id, projected_at
            """;

    private static final String DETAILS_COLUMNS = """
            policy_id, market_id, market_version, issued_by, issue_reason,
            cancellation_id, cancellation_status, cancellation_effective_date,
            cancellation_requested_at, cancellation_requested_by,
            cancellation_reason, cancellation_withdrawn_at,
            cancellation_withdrawn_by, cancellation_withdrawal_reason,
            aggregate_version, projected_at
            """;

    private static final String VERSION_COLUMNS = """
            policy_id, version_number, previous_version_number, insured_value,
            annual_premium, currency, effective_date, created_at, created_by,
            reason, aggregate_version, event_id, projected_at
            """;

    private static final String MOVEMENT_COLUMNS = """
            movement_id, policy_id, movement_type, amount, currency,
            effective_date, created_at, performed_by, reason,
            policy_version_number, cancellation_id, related_movement_id,
            aggregate_version, event_id, projected_at
            """;

    private static final String INSERT_SUMMARY = "INSERT INTO read_model.policy_summary (" + SUMMARY_COLUMNS + """
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (policy_id) DO NOTHING
            """;

    private static final String INSERT_DETAILS = "INSERT INTO read_model.policy_details (" + DETAILS_COLUMNS + """
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String INSERT_VERSION = "INSERT INTO read_model.policy_version_view (" + VERSION_COLUMNS
            + """
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """;

    private static final String INSERT_MOVEMENT = "INSERT INTO read_model.premium_movement_view ("
            + MOVEMENT_COLUMNS + """
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """;

    private final JdbcTemplate jdbcTemplate;

    private final NamedParameterJdbcTemplate namedJdbcTemplate;

    public PolicyReadModelRepositoryAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate);
        this.namedJdbcTemplate = new NamedParameterJdbcTemplate(jdbcTemplate);
    }

    // Write side

    @Override
    public void insertIssued(IssuedPolicyProjection issued) {

        Objects.requireNonNull(issued, "Issued policy is required");

        requireTransaction();

        PolicySummaryEntity summary = PolicyEntityMapper.toEntity(issued.summary());

        int inserted = jdbcTemplate.update(
                INSERT_SUMMARY,
                summary.policyId(),
                summary.policyNumber(),
                summary.quoteId(),
                summary.businessName(),
                summary.businessType(),
                summary.startDate(),
                summary.endDate(),
                summary.currency(),
                summary.latestVersionNumber(),
                summary.netPremium(),
                summary.cancellationEffectiveDate(),
                timestamp(summary.issuedAt()),
                summary.aggregateVersion(),
                summary.lastEventId(),
                timestamp(summary.projectedAt()));

        if (inserted != 1) {
            throw new ProjectionIntegrityException("Policy " + summary.policyId() + " is already projected");
        }

        PolicyDetailsEntity details = PolicyEntityMapper.toEntity(issued.details());

        jdbcTemplate.update(
                INSERT_DETAILS,
                details.policyId(),
                details.marketId(),
                details.marketVersion(),
                details.issuedBy(),
                details.issueReason(),
                details.cancellationId(),
                details.cancellationStatus(),
                details.cancellationEffectiveDate(),
                timestamp(details.cancellationRequestedAt()),
                details.cancellationRequestedBy(),
                details.cancellationReason(),
                timestamp(details.cancellationWithdrawnAt()),
                details.cancellationWithdrawnBy(),
                details.cancellationWithdrawalReason(),
                details.aggregateVersion(),
                timestamp(details.projectedAt()));

        insertVersion(issued.initialVersion());
        insertMovements(issued.movements());
    }

    @Override
    public void applyVersion(PolicyVersionChange change) {

        Objects.requireNonNull(change, "Version change is required");

        requireTransaction();

        updateSummary(change);
        updateDetails(change);

        change.endorsement().ifPresent(this::insertVersion);
        var withdrawal = change.withdrawal();
        if (withdrawal != null && jdbcTemplate.update("""
                UPDATE read_model.policy_version_view SET withdrawn_at = ?, withdrawn_by = ?, withdrawal_reason = ?
                WHERE policy_id = ? AND version_number = ? AND withdrawn_at IS NULL
                """, java.sql.Timestamp.from(withdrawal.withdrawnAt()), withdrawal.withdrawnBy(),
                withdrawal.withdrawalReason(), change.policyId(), withdrawal.versionNumber()) != 1) {
            throw new IllegalStateException("Missing pending endorsement");
        }

        insertMovements(change.movements());
    }

    private void updateSummary(PolicyVersionChange change) {

        var set = new StringBuilder("""
                UPDATE read_model.policy_summary
                SET aggregate_version = :version,
                    last_event_id = :lastEventId,
                    projected_at = :projectedAt,
                    net_premium = net_premium + :netPremiumDelta
                """);

        var where = new StringBuilder("""
                 WHERE policy_id = :policyId
                  AND aggregate_version = :previousVersion
                  AND currency = :currency
                """);

        var parameters = new MapSqlParameterSource()
                .addValue("version", change.stamp().aggregateVersion())
                .addValue("previousVersion", change.stamp().previousVersion())
                .addValue("lastEventId", change.stamp().lastEventId())
                .addValue("projectedAt", timestamp(change.stamp().projectedAt()))
                .addValue("netPremiumDelta", change.netPremiumDelta().amount())
                .addValue("policyId", change.policyId())
                .addValue("currency", change.currency().getCurrencyCode());

        change.endorsement().ifPresent(version -> {
            set.append(", latest_version_number = :newVersionNumber");
            where.append(" AND latest_version_number = :newVersionNumber - 1");
            parameters.addValue("newVersionNumber", version.versionNumber());
        });

        change.cancellation().ifPresent(cancellation -> {
            switch (cancellation) {
                case CancellationChange.Scheduled scheduled -> {
                    set.append(", cancellation_effective_date = :cancellationEffectiveDate");
                    where.append(" AND cancellation_effective_date IS NULL");
                    parameters.addValue("cancellationEffectiveDate", scheduled.effectiveDate());
                }
                case CancellationChange.Withdrawn withdrawn -> {
                    set.append(", cancellation_effective_date = NULL");
                    where.append(" AND cancellation_effective_date IS NOT NULL");
                }
            }
        });

        int updated = namedJdbcTemplate.update(set.append(where).toString(), parameters);

        if (updated != 1) {
            throw new ProjectionIntegrityException(
                    "Policy " + change.policyId() + " cannot take aggregate version "
                            + change.stamp().aggregateVersion()
                            + " (missing, at another version, in another currency, or conflicting state)");
        }
    }

    private void updateDetails(PolicyVersionChange change) {

        var set = new StringBuilder("""
                UPDATE read_model.policy_details
                SET aggregate_version = :version,
                    projected_at = :projectedAt
                """);

        var where = new StringBuilder("""
                 WHERE policy_id = :policyId
                  AND aggregate_version = :previousVersion
                """);

        var parameters = new MapSqlParameterSource()
                .addValue("version", change.stamp().aggregateVersion())
                .addValue("previousVersion", change.stamp().previousVersion())
                .addValue("projectedAt", timestamp(change.stamp().projectedAt()))
                .addValue("policyId", change.policyId());

        change.cancellation().ifPresent(cancellation -> {
            switch (cancellation) {
                case CancellationChange.Scheduled scheduled -> {
                    set.append("""
                            , cancellation_id = :cancellationId,
                              cancellation_status = 'SCHEDULED',
                              cancellation_effective_date = :effectiveDate,
                              cancellation_requested_at = :requestedAt,
                              cancellation_requested_by = :requestedBy,
                              cancellation_reason = :reason,
                              cancellation_withdrawn_at = NULL,
                              cancellation_withdrawn_by = NULL,
                              cancellation_withdrawal_reason = NULL
                            """);
                    where.append(" AND (cancellation_status IS NULL OR cancellation_status = 'WITHDRAWN')");
                    parameters
                            .addValue("cancellationId", scheduled.cancellationId())
                            .addValue("effectiveDate", scheduled.effectiveDate())
                            .addValue("requestedAt", timestamp(scheduled.requestedAt()))
                            .addValue("requestedBy", scheduled.requestedBy())
                            .addValue("reason", scheduled.reason());
                }
                case CancellationChange.Withdrawn withdrawn -> {
                    set.append("""
                            , cancellation_status = 'WITHDRAWN',
                              cancellation_withdrawn_at = :withdrawnAt,
                              cancellation_withdrawn_by = :withdrawnBy,
                              cancellation_withdrawal_reason = :withdrawalReason
                            """);
                    where.append(" AND cancellation_id = :cancellationId AND cancellation_status = 'SCHEDULED'");
                    parameters
                            .addValue("cancellationId", withdrawn.cancellationId())
                            .addValue("withdrawnAt", timestamp(withdrawn.withdrawnAt()))
                            .addValue("withdrawnBy", withdrawn.withdrawnBy())
                            .addValue("withdrawalReason", withdrawn.withdrawalReason());
                }
            }
        });

        int updated = namedJdbcTemplate.update(set.append(where).toString(), parameters);

        if (updated != 1) {
            throw new ProjectionIntegrityException(
                    "Policy details of " + change.policyId() + " cannot take aggregate version "
                            + change.stamp().aggregateVersion());
        }
    }

    private void insertVersion(PolicyVersionRecord version) {

        PolicyVersionEntity entity = PolicyEntityMapper.toEntity(version);

        jdbcTemplate.update(
                INSERT_VERSION,
                entity.policyId(),
                entity.versionNumber(),
                entity.previousVersionNumber(),
                entity.insuredValue(),
                entity.annualPremium(),
                entity.currency(),
                entity.effectiveDate(),
                timestamp(entity.createdAt()),
                entity.createdBy(),
                entity.reason(),
                entity.aggregateVersion(),
                entity.eventId(),
                timestamp(entity.projectedAt()));
    }

    private void insertMovements(List<PremiumMovementRecord> movements) {

        if (movements.isEmpty()) {
            return;
        }

        List<Object[]> rows = movements.stream()
                .map(PolicyEntityMapper::toEntity)
                .map(PolicyReadModelRepositoryAdapter::movementRow)
                .toList();

        jdbcTemplate.batchUpdate(INSERT_MOVEMENT, rows);
    }

    private static Object[] movementRow(PremiumMovementEntity entity) {
        return new Object[] {
                entity.movementId(),
                entity.policyId(),
                entity.movementType(),
                entity.amount(),
                entity.currency(),
                entity.effectiveDate(),
                timestamp(entity.createdAt()),
                entity.performedBy(),
                entity.reason(),
                entity.policyVersionNumber(),
                entity.cancellationId(),
                entity.relatedMovementId(),
                entity.aggregateVersion(),
                entity.eventId(),
                timestamp(entity.projectedAt())
        };
    }

    // Read side

    @Override
    public Optional<PolicySummary> findSummary(UUID policyId) {
        return findSummaryWhere("policy_id = ?", policyId);
    }

    @Override
    public Optional<PolicySummary> findSummaryByPolicyNumber(String policyNumber) {
        return findSummaryWhere("policy_number = ?", policyNumber);
    }

    private Optional<PolicySummary> findSummaryWhere(String condition, Object value) {

        return jdbcTemplate.query(
                "SELECT " + SUMMARY_COLUMNS + " FROM read_model.policy_summary WHERE " + condition,
                PolicyEntityMapper.SUMMARY_ROW_MAPPER,
                value)
                .stream()
                .findFirst()
                .map(PolicyEntityMapper::toModel);
    }

    @Override
    public Optional<PolicyDetails> findDetails(UUID policyId) {

        return jdbcTemplate.query(
                "SELECT " + DETAILS_COLUMNS + " FROM read_model.policy_details WHERE policy_id = ?",
                PolicyEntityMapper.DETAILS_ROW_MAPPER,
                policyId)
                .stream()
                .findFirst()
                .map(PolicyEntityMapper::toModel);
    }

    @Override
    public List<PolicyVersionRecord> findVersions(UUID policyId) {

        return jdbcTemplate.query(
                "SELECT " + VERSION_COLUMNS + ", withdrawn_at, withdrawn_by, withdrawal_reason FROM read_model.policy_version_view"
                        + " WHERE policy_id = ? ORDER BY version_number",
                PolicyEntityMapper.VERSION_ROW_MAPPER,
                policyId)
                .stream()
                .map(PolicyEntityMapper::toModel)
                .toList();
    }

    @Override
    public Map<UUID, List<PolicyVersionRecord>> findVersions(Collection<UUID> policyIds) {

        if (policyIds.isEmpty()) {
            return Map.of();
        }

        return namedJdbcTemplate.query(
                "SELECT " + VERSION_COLUMNS + ", withdrawn_at, withdrawn_by, withdrawal_reason FROM read_model.policy_version_view"
                        + " WHERE policy_id IN (:policyIds) ORDER BY policy_id, version_number",
                new MapSqlParameterSource("policyIds", policyIds),
                PolicyEntityMapper.VERSION_ROW_MAPPER)
                .stream()
                .map(PolicyEntityMapper::toModel)
                .collect(Collectors.groupingBy(
                        PolicyVersionRecord::policyId,
                        LinkedHashMap::new,
                        Collectors.toList()));
    }

    @Override
    public ProjectionPage<PremiumMovementRecord> findMovements(UUID policyId, PageQuery page) {

        Long total = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM read_model.premium_movement_view WHERE policy_id = ?",
                Long.class,
                policyId);

        var content = jdbcTemplate.query(
                "SELECT " + MOVEMENT_COLUMNS + " FROM read_model.premium_movement_view"
                        + " WHERE policy_id = ?"
                        + " ORDER BY effective_date, created_at, aggregate_version, movement_id LIMIT ? OFFSET ?",
                PolicyEntityMapper.MOVEMENT_ROW_MAPPER,
                policyId,
                page.size(),
                page.offset())
                .stream()
                .map(PolicyEntityMapper::toModel)
                .toList();

        return new ProjectionPage<>(content, page.page(), page.size(), total == null ? 0 : total);
    }

    /**
     * The status predicates are the SQL form of
     * {@code PolicyStatusEvaluator.status} (same precedence); the read model
     * tests check both against each other for every status.
     */
    @Override
    public ProjectionPage<PolicySummary> search(PolicySearchCriteria criteria, LocalDate asOf, PageQuery page) {

        Objects.requireNonNull(criteria, "Criteria are required");
        Objects.requireNonNull(asOf, "Business date is required");
        Objects.requireNonNull(page, "Page is required");

        var where = new StringBuilder(" WHERE TRUE");
        var parameters = new MapSqlParameterSource()
                .addValue("asOf", asOf)
                .addValue("limit", page.size())
                .addValue("offset", page.offset());

        if (criteria.status() != null) {
            where.append(switch (criteria.status()) {
                case PENDING -> " AND start_date > :asOf";
                case CANCELLED -> " AND start_date <= :asOf AND cancellation_effective_date <= :asOf";
                case EXPIRED -> " AND start_date <= :asOf AND end_date < :asOf"
                        + " AND (cancellation_effective_date IS NULL OR cancellation_effective_date > :asOf)";
                case CANCELLATION_SCHEDULED -> " AND start_date <= :asOf AND end_date >= :asOf"
                        + " AND cancellation_effective_date > :asOf";
                // ACTIVE as a filter means "in force on asOf": it includes
                // policies whose cancellation is scheduled for a later date
                // (displayed status CANCELLATION_SCHEDULED, still covered).
                case ACTIVE -> " AND start_date <= :asOf AND end_date >= :asOf"
                        + " AND (cancellation_effective_date IS NULL OR cancellation_effective_date > :asOf)";
            });
        }

        if (criteria.businessType() != null) {
            where.append(" AND business_type = :businessType");
            parameters.addValue("businessType", criteria.businessType());
        }

        if (criteria.businessNamePrefix() != null) {
            where.append(" AND LOWER(business_name) LIKE LOWER(:namePrefix) ESCAPE '\\'");
            parameters.addValue("namePrefix", likePrefix(criteria.businessNamePrefix()));
        }

        if (criteria.policyNumber() != null) {
            where.append(" AND policy_number = :policyNumber");
            parameters.addValue("policyNumber", criteria.policyNumber());
        }

        if (criteria.quoteId() != null) {
            where.append(" AND quote_id = :quoteId");
            parameters.addValue("quoteId", criteria.quoteId());
        }

        Long total = namedJdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM read_model.policy_summary" + where,
                parameters,
                Long.class);

        var content = namedJdbcTemplate.query(
                "SELECT " + SUMMARY_COLUMNS + " FROM read_model.policy_summary" + where
                        + " ORDER BY issued_at DESC, policy_id DESC LIMIT :limit OFFSET :offset",
                parameters,
                PolicyEntityMapper.SUMMARY_ROW_MAPPER)
                .stream()
                .map(PolicyEntityMapper::toModel)
                .toList();

        return new ProjectionPage<>(content, page.page(), page.size(), total == null ? 0 : total);
    }
}
