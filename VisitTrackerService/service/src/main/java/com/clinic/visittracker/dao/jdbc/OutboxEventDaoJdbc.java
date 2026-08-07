package com.clinic.visittracker.dao.jdbc;

import com.clinic.visittracker.dao.OutboxEventDao;
import com.clinic.visittracker.dao.mapper.OutboxEventRowMapper;
import com.clinic.visittracker.entity.OutboxEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class OutboxEventDaoJdbc implements OutboxEventDao {

    private static final OutboxEventRowMapper OUTBOX_EVENT_ROW_MAPPER = new OutboxEventRowMapper();

    private final NamedParameterJdbcTemplate jdbcTemplate;

    @Override
    public OutboxEvent insert(OutboxEvent event) {
        String sql = """
                INSERT INTO outbox_event (event_id, exchange, routing_key, payload, created_at)
                VALUES (:eventId, :exchange, :routingKey, :payload, :createdAt)
                RETURNING id
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("eventId", event.getEventId())
                .addValue("exchange", event.getExchange())
                .addValue("routingKey", event.getRoutingKey())
                .addValue("payload", event.getPayload())
                .addValue("createdAt", utc(event.getCreatedAt()));
        Long id = jdbcTemplate.queryForObject(sql, params, Long.class);
        event.setId(id);
        return event;
    }

    @Override
    public List<OutboxEvent> findUnpublishedForUpdateSkipLocked(int limit) {
        // served by idx_outbox_event_unpublished (partial index on published_at IS NULL)
        String sql = """
                SELECT id, event_id, exchange, routing_key, payload, created_at, published_at
                FROM outbox_event
                WHERE published_at IS NULL
                ORDER BY id
                LIMIT :limit
                FOR UPDATE SKIP LOCKED
                """;
        return jdbcTemplate.query(sql, new MapSqlParameterSource("limit", limit), OUTBOX_EVENT_ROW_MAPPER);
    }

    @Override
    public void markPublished(long id, Instant publishedAt) {
        jdbcTemplate.update("UPDATE outbox_event SET published_at = :publishedAt WHERE id = :id",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("publishedAt", utc(publishedAt)));
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
