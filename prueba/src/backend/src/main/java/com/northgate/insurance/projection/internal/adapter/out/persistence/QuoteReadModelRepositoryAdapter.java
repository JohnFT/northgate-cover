package com.northgate.insurance.projection.internal.adapter.out.persistence;

import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.likePrefix;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.requireTransaction;
import static com.northgate.insurance.projection.internal.adapter.out.persistence.JdbcSupport.timestamp;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import com.northgate.insurance.projection.internal.adapter.out.persistence.entities.QuoteSummaryEntity;
import com.northgate.insurance.projection.internal.adapter.out.persistence.mappers.QuoteSummaryEntityMapper;
import com.northgate.insurance.projection.internal.application.exceptions.ProjectionIntegrityException;
import com.northgate.insurance.projection.internal.application.models.PageQuery;
import com.northgate.insurance.projection.internal.application.models.ProjectionPage;
import com.northgate.insurance.projection.internal.application.models.VersionStamp;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteReviewStatus;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteSearchCriteria;
import com.northgate.insurance.projection.internal.application.models.quote.QuoteSummary;
import com.northgate.insurance.projection.internal.application.ports.QuoteProjectionRepositoryInterface;
import com.northgate.insurance.projection.internal.application.ports.QuoteQueryRepositoryInterface;

/** {@code read_model.quote_summary}: guarded writes and filtered reads. */
public class QuoteReadModelRepositoryAdapter
        implements QuoteProjectionRepositoryInterface, QuoteQueryRepositoryInterface {

    private static final String COLUMNS = """
            quote_id, business_name, business_id_type, business_id_number, business_type, insured_value, annual_premium,
            currency, start_date, created_at, created_by, expires_at, lifecycle_status,
            review_status, reviewed_at, market_id, market_version, policy_id,
            issued_at, aggregate_version, last_event_id, projected_at
            """;

    /** Review details are only written by recordReview, never on insert. */
    private static final String SELECT_COLUMNS = COLUMNS + ", reviewed_by, review_reason\n";

    private static final String INSERT = "INSERT INTO read_model.quote_summary (" + COLUMNS + """
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (quote_id) DO NOTHING
            """;

    private static final String RECORD_REVIEW = """
            UPDATE read_model.quote_summary
            SET review_status = ?,
                reviewed_at = ?,
                reviewed_by = ?,
                review_reason = ?,
                aggregate_version = ?,
                last_event_id = ?,
                projected_at = ?
            WHERE quote_id = ?
              AND aggregate_version = ?
            """;

    private static final String RECORD_ISSUANCE = """
            UPDATE read_model.quote_summary
            SET lifecycle_status = 'ISSUED',
                policy_id = ?,
                issued_at = ?,
                aggregate_version = ?,
                last_event_id = ?,
                projected_at = ?
            WHERE quote_id = ?
              AND aggregate_version = ?
            """;

    private static final String FIND_BY_ID = "SELECT " + SELECT_COLUMNS + """
            FROM read_model.quote_summary
            WHERE quote_id = ?
            """;

    private final JdbcTemplate jdbcTemplate;

    private final NamedParameterJdbcTemplate namedJdbcTemplate;

    public QuoteReadModelRepositoryAdapter(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate);
        this.namedJdbcTemplate = new NamedParameterJdbcTemplate(jdbcTemplate);
    }

    @Override
    public void insertCreated(QuoteSummary summary) {

        requireTransaction();

        QuoteSummaryEntity entity = QuoteSummaryEntityMapper.toEntity(summary);

        int inserted = jdbcTemplate.update(
                INSERT,
                entity.quoteId(),
                entity.businessName(),
                entity.businessIdType(), entity.businessIdNumber(),
                entity.businessType(),
                entity.insuredValue(),
                entity.annualPremium(),
                entity.currency(),
                entity.startDate(),
                timestamp(entity.createdAt()),
                entity.createdBy(),
                timestamp(entity.expiresAt()),
                entity.lifecycleStatus(),
                entity.reviewStatus(),
                timestamp(entity.reviewedAt()),
                entity.marketId(),
                entity.marketVersion(),
                entity.policyId(),
                timestamp(entity.issuedAt()),
                entity.aggregateVersion(),
                entity.lastEventId(),
                timestamp(entity.projectedAt()));

        if (inserted != 1) {
            throw new ProjectionIntegrityException("Quote " + summary.quoteId() + " is already projected");
        }
    }

    @Override
    public void recordReview(UUID quoteId, QuoteReviewStatus reviewStatus, Instant reviewedAt, UUID reviewedBy,
            String reviewReason, VersionStamp stamp) {

        requireTransaction();

        int updated = jdbcTemplate.update(
                RECORD_REVIEW,
                reviewStatus.name(),
                timestamp(reviewedAt),
                reviewedBy,
                reviewReason,
                stamp.aggregateVersion(),
                stamp.lastEventId(),
                timestamp(stamp.projectedAt()),
                quoteId,
                stamp.previousVersion());

        requireVersion(updated, quoteId, stamp);
    }

    @Override
    public void recordIssuance(UUID quoteId, UUID policyId, Instant issuedAt, VersionStamp stamp) {

        requireTransaction();

        int updated = jdbcTemplate.update(
                RECORD_ISSUANCE,
                policyId,
                timestamp(issuedAt),
                stamp.aggregateVersion(),
                stamp.lastEventId(),
                timestamp(stamp.projectedAt()),
                quoteId,
                stamp.previousVersion());

        requireVersion(updated, quoteId, stamp);
    }

    @Override
    public Optional<QuoteSummary> findById(UUID quoteId) {

        return jdbcTemplate.query(FIND_BY_ID, QuoteSummaryEntityMapper.ROW_MAPPER, quoteId)
                .stream()
                .findFirst()
                .map(QuoteSummaryEntityMapper::toModel);
    }

    @Override
    public ProjectionPage<QuoteSummary> search(QuoteSearchCriteria criteria, Instant now, PageQuery page) {

        Objects.requireNonNull(criteria, "Criteria are required");
        Objects.requireNonNull(now, "Evaluation time is required");
        Objects.requireNonNull(page, "Page is required");

        var where = new StringBuilder(" WHERE TRUE");
        var parameters = new MapSqlParameterSource()
                .addValue("now", timestamp(now))
                .addValue("limit", page.size())
                .addValue("offset", page.offset());

        if (criteria.status() != null) {
            where.append(switch (criteria.status()) {
                case OPEN -> " AND lifecycle_status = 'OPEN' AND expires_at > :now";
                case EXPIRED -> " AND lifecycle_status = 'OPEN' AND expires_at <= :now";
                case ISSUED -> " AND lifecycle_status = 'ISSUED'";
            });
        }

        // Apply before both count and pagination. Match Quote.validateIssuance on the UTC business date.
        if (criteria.readyToIssue()) {
            where.append(" AND lifecycle_status = 'OPEN' AND created_at <= :now AND expires_at > :now"
                    + " AND review_status IN ('NOT_REQUIRED', 'APPROVED') AND start_date >= :today");
            parameters.addValue("today", now.atZone(java.time.ZoneOffset.UTC).toLocalDate());
        }

        if (!criteria.reviewStatuses().isEmpty()) {
            where.append(" AND review_status IN (:reviewStatus)");
            parameters.addValue("reviewStatus", criteria.reviewStatuses().stream().map(Enum::name).toList());
        }

        if (criteria.businessType() != null) {
            where.append(" AND business_type = :businessType");
            parameters.addValue("businessType", criteria.businessType());
        }

        if (criteria.businessIdNumber() != null) {
            where.append(" AND business_id_number = :businessIdNumber");
            parameters.addValue("businessIdNumber", criteria.businessIdNumber());
        }
        if (criteria.businessNamePrefix() != null) {
            where.append(" AND LOWER(business_name) LIKE LOWER(:namePrefix) ESCAPE '\\'");
            parameters.addValue("namePrefix", likePrefix(criteria.businessNamePrefix()));
        }

        Long total = namedJdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM read_model.quote_summary" + where,
                parameters,
                Long.class);

        var content = namedJdbcTemplate.query(
                "SELECT " + SELECT_COLUMNS + " FROM read_model.quote_summary" + where
                        + (criteria.reviewHistory() ? " ORDER BY reviewed_at DESC" : " ORDER BY created_at DESC")
                        + ", quote_id DESC LIMIT :limit OFFSET :offset",
                parameters,
                QuoteSummaryEntityMapper.ROW_MAPPER)
                .stream()
                .map(QuoteSummaryEntityMapper::toModel)
                .toList();

        return new ProjectionPage<>(content, page.page(), page.size(), total == null ? 0 : total);
    }

    private static void requireVersion(int updated, UUID quoteId, VersionStamp stamp) {
        if (updated != 1) {
            throw new ProjectionIntegrityException(
                    "Quote " + quoteId + " is not projected at version " + stamp.previousVersion());
        }
    }
}
