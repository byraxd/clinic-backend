package com.clinic.visittracker.dao.mapper;

import com.clinic.visittracker.entity.OutboxEvent;
import org.springframework.jdbc.core.RowMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;

public class OutboxEventRowMapper implements RowMapper<OutboxEvent> {

    @Override
    public OutboxEvent mapRow(ResultSet rs, int rowNum) throws SQLException {
        return OutboxEvent.builder()
                .id(rs.getLong("id"))
                .eventId(rs.getObject("event_id", UUID.class))
                .exchange(rs.getString("exchange"))
                .routingKey(rs.getString("routing_key"))
                .payload(rs.getString("payload"))
                .createdAt(instant(rs, "created_at"))
                .publishedAt(instant(rs, "published_at"))
                .build();
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
