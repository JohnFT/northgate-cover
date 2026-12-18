package com.northgate.simple.repository;

import static com.northgate.simple.repository.Sql.ts;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.northgate.simple.bean.entity.PolicyVersion;
import com.northgate.simple.mapper.PolicyMapper;

@Repository
public class PolicyVersionRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public PolicyVersionRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean insert(PolicyVersion v) {
        return jdbc.update("""
                INSERT INTO policy_versions (policy_id, version_number, insured_value, annual_premium,
                    effective_date, reason, created_at, created_by)
                VALUES (:policyId, :number, :insuredValue, :annualPremium, :effectiveDate, :reason, :createdAt,
                    :createdBy)
                ON CONFLICT (policy_id, version_number) DO NOTHING
                """, new MapSqlParameterSource().addValue("policyId", v.policyId())
                .addValue("number", v.versionNumber()).addValue("insuredValue", v.insuredValue())
                .addValue("annualPremium", v.annualPremium()).addValue("effectiveDate", v.effectiveDate())
                .addValue("reason", v.reason()).addValue("createdAt", ts(v.createdAt()))
                .addValue("createdBy", v.createdBy())) == 1;
    }

    /** Oldest first. */
    public List<PolicyVersion> findByPolicy(UUID policyId) {
        return jdbc.query("SELECT * FROM policy_versions WHERE policy_id = :id ORDER BY version_number",
                new MapSqlParameterSource("id", policyId), PolicyMapper.VERSION);
    }
}
