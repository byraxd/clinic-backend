package com.clinic.doctorservice.dao.jdbc;

import com.clinic.doctorservice.dao.DoctorDao;
import com.clinic.doctorservice.dao.mapper.DoctorRowMapper;
import com.clinic.doctorservice.entity.Doctor;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class DoctorDaoJdbc implements DoctorDao {

    private static final DoctorRowMapper DOCTOR_ROW_MAPPER = new DoctorRowMapper();

    private static final String ALL_COLUMNS =
            "id, first_name, last_name, specialization, email, phone, created_at, updated_at";

    private static final String INSERT_SQL = """
            INSERT INTO doctor (first_name, last_name, specialization, email, phone)
            VALUES (:firstName, :lastName, :specialization, :email, :phone)
            RETURNING\s""" + ALL_COLUMNS;

    // served by doctor_pkey
    private static final String FIND_BY_ID_SQL =
            "SELECT " + ALL_COLUMNS + " FROM doctor WHERE id = :id";

    private static final String UPDATE_SQL = """
            UPDATE doctor
            SET first_name = :firstName,
                last_name = :lastName,
                specialization = :specialization,
                email = :email,
                phone = :phone,
                updated_at = now()
            WHERE id = :id
            RETURNING\s""" + ALL_COLUMNS;

    private static final String DELETE_SQL = "DELETE FROM doctor WHERE id = :id";

    private final NamedParameterJdbcTemplate jdbcTemplate;

    @Override
    public Doctor create(Doctor doctor) {
        return jdbcTemplate.queryForObject(INSERT_SQL, doctorParams(doctor), DOCTOR_ROW_MAPPER);
    }

    @Override
    public Optional<Doctor> findById(Long id) {
        List<Doctor> rows = jdbcTemplate.query(
                FIND_BY_ID_SQL, new MapSqlParameterSource("id", id), DOCTOR_ROW_MAPPER);
        return rows.stream().findFirst();
    }

    @Override
    public List<Doctor> findPage(String name, String specialization, int limit, long offset) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("limit", limit)
                .addValue("offset", offset);
        String sql = "SELECT " + ALL_COLUMNS + " FROM doctor"
                + buildWhere(name, specialization, params)
                + " ORDER BY id LIMIT :limit OFFSET :offset";
        return jdbcTemplate.query(sql, params, DOCTOR_ROW_MAPPER);
    }

    @Override
    public long count(String name, String specialization) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = "SELECT COUNT(*) FROM doctor" + buildWhere(name, specialization, params);
        Long total = jdbcTemplate.queryForObject(sql, params, Long.class);
        return total == null ? 0 : total;
    }

    @Override
    public Optional<Doctor> update(Doctor doctor) {
        MapSqlParameterSource params = doctorParams(doctor).addValue("id", doctor.getId());
        return jdbcTemplate.query(UPDATE_SQL, params, DOCTOR_ROW_MAPPER).stream().findFirst();
    }

    @Override
    public boolean delete(Long id) {
        return jdbcTemplate.update(DELETE_SQL, new MapSqlParameterSource("id", id)) > 0;
    }

    /**
     * Single WHERE builder shared by {@link #count} and {@link #findPage} so a page and its
     * total can never disagree. Structure only is dynamic; every value is bound by name.
     */
    private String buildWhere(String name, String specialization, MapSqlParameterSource params) {
        List<String> conditions = new ArrayList<>();
        if (StringUtils.hasText(name)) {
            // substring search requires a leading wildcard, so this scans rather than uses an index;
            // acceptable at registry scale (documented in README)
            conditions.add("(first_name ILIKE :namePattern ESCAPE '\\' OR last_name ILIKE :namePattern ESCAPE '\\')");
            params.addValue("namePattern", "%" + escapeLike(name) + "%");
        }
        if (StringUtils.hasText(specialization)) {
            conditions.add("specialization = :specialization");
            params.addValue("specialization", specialization);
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

    private static MapSqlParameterSource doctorParams(Doctor doctor) {
        return new MapSqlParameterSource()
                .addValue("firstName", doctor.getFirstName())
                .addValue("lastName", doctor.getLastName())
                .addValue("specialization", doctor.getSpecialization())
                .addValue("email", doctor.getEmail())
                .addValue("phone", doctor.getPhone());
    }
}
