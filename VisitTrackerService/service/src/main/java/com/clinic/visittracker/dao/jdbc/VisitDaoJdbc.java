package com.clinic.visittracker.dao.jdbc;

import com.clinic.visittracker.dao.VisitDao;
import com.clinic.visittracker.dao.VisitSearchCriteria;
import com.clinic.visittracker.dao.mapper.VisitRowMapper;
import com.clinic.visittracker.entity.Visit;
import com.clinic.visittracker.entity.VisitStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class VisitDaoJdbc implements VisitDao {

    private static final VisitRowMapper VISIT_ROW_MAPPER = new VisitRowMapper();

    private static final String SELECT_BASE = """
            SELECT id, patient_id, doctor_name, start_time, end_time, status, reason, created_at, updated_at
            FROM visit
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    @Override
    public Visit insert(Visit visit) {
        String sql = """
                INSERT INTO visit (patient_id, doctor_name, start_time, end_time, status, reason, created_at, updated_at)
                VALUES (:patientId, :doctorName, :startTime, :endTime, :status, :reason, :createdAt, :updatedAt)
                RETURNING id
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("patientId", visit.getPatientId())
                .addValue("doctorName", visit.getDoctorName())
                .addValue("startTime", utc(visit.getStartTime()))
                .addValue("endTime", utc(visit.getEndTime()))
                .addValue("status", visit.getStatus().name())
                .addValue("reason", visit.getReason())
                .addValue("createdAt", utc(visit.getCreatedAt()))
                .addValue("updatedAt", utc(visit.getUpdatedAt()));
        Long id = jdbcTemplate.queryForObject(sql, params, Long.class);
        visit.setId(id);
        return visit;
    }

    @Override
    public Optional<Visit> findById(long id) {
        // served by visit_pkey
        return queryOne(SELECT_BASE + " WHERE id = :id", new MapSqlParameterSource("id", id));
    }

    @Override
    public Optional<Visit> findByIdForUpdate(long id) {
        // served by visit_pkey; row lock held until transaction end
        return queryOne(SELECT_BASE + " WHERE id = :id FOR UPDATE", new MapSqlParameterSource("id", id));
    }

    @Override
    public void acquirePatientBookingLock(long patientId) {
        // Transaction-scoped advisory lock keyed by patient id: FOR UPDATE alone cannot
        // fence a phantom insert when the patient has no visits yet (nothing to lock),
        // so concurrent creations for the same patient are serialized here first.
        jdbcTemplate.query("SELECT pg_advisory_xact_lock(:patientId)",
                new MapSqlParameterSource("patientId", patientId),
                rs -> null);
    }

    @Override
    public boolean hasOverlappingVisitForUpdate(long patientId, Instant startTime, Instant endTime) {
        // Half-open interval semantics: adjacent visits (end == next start) do NOT overlap.
        // served by idx_visit_patient_start_end
        String sql = """
                SELECT id FROM visit
                WHERE patient_id = :patientId
                  AND status <> :cancelled
                  AND start_time < :endTime
                  AND end_time > :startTime
                FOR UPDATE
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("patientId", patientId)
                .addValue("cancelled", VisitStatus.CANCELLED.name())
                .addValue("startTime", utc(startTime))
                .addValue("endTime", utc(endTime));
        return !jdbcTemplate.queryForList(sql, params, Long.class).isEmpty();
    }

    @Override
    public void updateStatus(long id, VisitStatus status, Instant updatedAt) {
        String sql = "UPDATE visit SET status = :status, updated_at = :updatedAt WHERE id = :id";
        jdbcTemplate.update(sql, new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("status", status.name())
                .addValue("updatedAt", utc(updatedAt)));
    }

    @Override
    public long count(VisitSearchCriteria criteria) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = buildWhere(criteria, params);
        Long total = jdbcTemplate.queryForObject("SELECT count(*) FROM visit" + where, params, Long.class);
        return total == null ? 0 : total;
    }

    @Override
    public List<Visit> findPage(VisitSearchCriteria criteria, int page, int size) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String where = buildWhere(criteria, params);
        params.addValue("limit", size).addValue("offset", (long) page * size);
        String sql = SELECT_BASE + where + " ORDER BY start_time DESC, id DESC LIMIT :limit OFFSET :offset";
        return jdbcTemplate.query(sql, params, VISIT_ROW_MAPPER);
    }

    /**
     * Single WHERE builder shared by {@link #count} and {@link #findPage} so the
     * total and the page can never disagree; extend filters only here.
     */
    private String buildWhere(VisitSearchCriteria criteria, MapSqlParameterSource params) {
        List<String> conditions = new ArrayList<>();
        if (criteria.patientId() != null) {
            conditions.add("patient_id = :patientId");            // served by idx_visit_patient_start_end
            params.addValue("patientId", criteria.patientId());
        }
        if (criteria.status() != null) {
            conditions.add("status = :status");                   // served by idx_visit_status
            params.addValue("status", criteria.status().name());
        }
        if (criteria.fromTime() != null) {
            conditions.add("start_time >= :fromTime");            // served by idx_visit_start_time
            params.addValue("fromTime", utc(criteria.fromTime()));
        }
        if (criteria.toTime() != null) {
            conditions.add("start_time <= :toTime");
            params.addValue("toTime", utc(criteria.toTime()));
        }
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }

    private Optional<Visit> queryOne(String sql, MapSqlParameterSource params) {
        return jdbcTemplate.query(sql, params, VISIT_ROW_MAPPER).stream().findFirst();
    }

    /** Bind instants as UTC OffsetDateTime so the driver never applies the JVM zone. */
    private static OffsetDateTime utc(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
