package com.clinic.visittracker.dao.mapper;

import com.clinic.visittracker.entity.Visit;
import com.clinic.visittracker.entity.VisitStatus;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;

public class VisitRowMapper implements RowMapper<Visit> {

    @Override
    public Visit mapRow(ResultSet rs, int rowNum) throws SQLException {
        return Visit.builder()
                .id(rs.getLong("id"))
                .patientId(rs.getLong("patient_id"))
                .doctorName(rs.getString("doctor_name"))
                .startTime(instant(rs, "start_time"))
                .endTime(instant(rs, "end_time"))
                .status(VisitStatus.valueOf(rs.getString("status")))
                .reason(rs.getString("reason"))
                .createdAt(instant(rs, "created_at"))
                .updatedAt(instant(rs, "updated_at"))
                .build();
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
