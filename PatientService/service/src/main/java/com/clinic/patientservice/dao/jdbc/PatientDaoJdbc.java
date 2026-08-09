package com.clinic.patientservice.dao.jdbc;

import com.clinic.patientservice.dao.PatientDao;
import com.clinic.patientservice.dao.mapper.PatientRowMapper;
import com.clinic.patientservice.entity.Patient;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class PatientDaoJdbc implements PatientDao {

    private static final PatientRowMapper PATIENT_ROW_MAPPER = new PatientRowMapper();

    private static final String ALL_COLUMNS =
            "id, first_name, last_name, date_of_birth, email, phone, last_visit_date, created_at, updated_at";

    private static final String INSERT_SQL = """
            INSERT INTO patient (first_name, last_name, date_of_birth, email, phone)
            VALUES (:firstName, :lastName, :dateOfBirth, :email, :phone)
            RETURNING\s""" + ALL_COLUMNS;

    // served by patient_pkey
    private static final String FIND_BY_ID_SQL =
            "SELECT " + ALL_COLUMNS + " FROM patient WHERE id = :id";

    private static final String UPDATE_SQL = """
            UPDATE patient
            SET first_name = :firstName,
                last_name = :lastName,
                date_of_birth = :dateOfBirth,
                email = :email,
                phone = :phone,
                updated_at = now()
            WHERE id = :id
            RETURNING\s""" + ALL_COLUMNS;

    private static final String DELETE_SQL = "DELETE FROM patient WHERE id = :id";

    // GREATEST + COALESCE: an out-of-order or re-delivered event can never move the date backwards
    private static final String UPDATE_LAST_VISIT_SQL = """
            UPDATE patient
            SET last_visit_date = GREATEST(COALESCE(last_visit_date, :visitDate), :visitDate),
                updated_at = now()
            WHERE id = :patientId""";

    private final NamedParameterJdbcTemplate jdbcTemplate;

    @Override
    public Patient create(Patient patient) {
        return jdbcTemplate.queryForObject(INSERT_SQL, patientParams(patient), PATIENT_ROW_MAPPER);
    }

    @Override
    public Optional<Patient> findById(Long id) {
        List<Patient> rows = jdbcTemplate.query(
                FIND_BY_ID_SQL, new MapSqlParameterSource("id", id), PATIENT_ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public List<Patient> findPage(String name, String email, int limit, long offset) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("limit", limit)
                .addValue("offset", offset);
        String sql = "SELECT " + ALL_COLUMNS + " FROM patient"
                + buildWhere(name, email, params)
                + " ORDER BY id LIMIT :limit OFFSET :offset";
        return jdbcTemplate.query(sql, params, PATIENT_ROW_MAPPER);
    }

    @Override
    public long count(String name, String email) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = "SELECT COUNT(*) FROM patient" + buildWhere(name, email, params);
        Long total = jdbcTemplate.queryForObject(sql, params, Long.class);
        return total == null ? 0 : total;
    }

    @Override
    public Optional<Patient> update(Patient patient) {
        MapSqlParameterSource params = patientParams(patient).addValue("id", patient.getId());
        return jdbcTemplate.query(UPDATE_SQL, params, PATIENT_ROW_MAPPER).stream().findFirst();
    }

    @Override
    public boolean delete(Long id) {
        return jdbcTemplate.update(DELETE_SQL, new MapSqlParameterSource("id", id)) > 0;
    }

    @Override
    public int updateLastVisitDate(Long patientId, LocalDate visitDate) {
        return jdbcTemplate.update(UPDATE_LAST_VISIT_SQL, new MapSqlParameterSource()
                .addValue("patientId", patientId)
                .addValue("visitDate", visitDate));
    }

    /**
     * Single WHERE builder shared by {@link #count} and {@link #findPage} so a page and its
     * total can never disagree. Structure only is dynamic; every value is bound by name.
     */
    private String buildWhere(String name, String email, MapSqlParameterSource params) {
        List<String> conditions = new ArrayList<>();
        if (StringUtils.hasText(name)) {
            // substring search requires a leading wildcard, so this scans rather than uses an index;
            // acceptable at registry scale (documented in README)
            conditions.add("(first_name ILIKE :namePattern ESCAPE '\\' OR last_name ILIKE :namePattern ESCAPE '\\')");
            params.addValue("namePattern", "%" + escapeLike(name) + "%");
        }
        if (StringUtils.hasText(email)) {
            // served by uq_patient_email
            conditions.add("email = :email");
            params.addValue("email", email);
        }
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }

    /**
     * Escapes LIKE wildcards in the user-supplied value; parameter binding does not do this.
     */
    private static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private static MapSqlParameterSource patientParams(Patient patient) {
        return new MapSqlParameterSource()
                .addValue("firstName", patient.getFirstName())
                .addValue("lastName", patient.getLastName())
                .addValue("dateOfBirth", patient.getDateOfBirth())
                .addValue("email", patient.getEmail())
                .addValue("phone", patient.getPhone());
    }
}
