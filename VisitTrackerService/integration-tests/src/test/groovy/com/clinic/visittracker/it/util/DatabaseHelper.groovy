package com.clinic.visittracker.it.util

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.core.simple.SimpleJdbcInsert

import javax.sql.DataSource
import java.sql.Timestamp
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Single point of direct DB access for integration tests. Not a Spring bean —
 * constructed per test by the abstract base. Fixture timestamps are explicit UTC
 * wall-clock strings, e.g. {@code '2026-09-01T10:00:00'}.
 */
class DatabaseHelper {

    private final JdbcClient jdbcClient
    private final SimpleJdbcInsert visitInsert
    private final SimpleJdbcInsert outboxInsert

    DatabaseHelper(DataSource dataSource) {
        jdbcClient = JdbcClient.create(dataSource)
        visitInsert = new SimpleJdbcInsert(new JdbcTemplate(dataSource))
                .withTableName('visit')
                .usingGeneratedKeyColumns('id')
        outboxInsert = new SimpleJdbcInsert(new JdbcTemplate(dataSource))
                .withTableName('outbox_event')
                .usingGeneratedKeyColumns('id')
    }

    void cleanDatabase() {
        // child-first in FK order (no FKs here, but outbox refers to visits logically)
        jdbcClient.sql('DELETE FROM outbox_event').update()
        jdbcClient.sql('DELETE FROM visit').update()
    }

    long insertVisitUtc(long patientId, String doctorName, String startUtc, String endUtc,
                        String status = 'SCHEDULED', String reason = null) {
        visitInsert.executeAndReturnKey([
                patient_id : patientId,
                doctor_name: doctorName,
                start_time : utc(startUtc),
                end_time   : utc(endUtc),
                status     : status,
                reason     : reason,
                created_at : Timestamp.from(Instant.now()),
                updated_at : Timestamp.from(Instant.now())]).longValue()
    }

    long countVisits() {
        jdbcClient.sql('SELECT count(*) FROM visit').query(Long).single()
    }

    String visitStatus(long id) {
        jdbcClient.sql('SELECT status FROM visit WHERE id = :id').param('id', id).query(String).single()
    }

    /** Inserts an unpublished outbox row (committed immediately) and returns its id. */
    long insertOutboxEvent(UUID eventId, String exchange, String routingKey, String payload) {
        outboxInsert.executeAndReturnKey([
                event_id   : eventId,
                exchange   : exchange,
                routing_key: routingKey,
                payload    : payload,
                created_at : Timestamp.from(Instant.now())]).longValue()
    }

    long countOutboxEvents() {
        jdbcClient.sql('SELECT count(*) FROM outbox_event').query(Long).single()
    }

    long countUnpublishedOutboxEvents() {
        jdbcClient.sql('SELECT count(*) FROM outbox_event WHERE published_at IS NULL').query(Long).single()
    }

    /** Binds as an absolute instant: the given wall-clock string is interpreted as UTC. */
    private static Timestamp utc(String wallClock) {
        Timestamp.from(LocalDateTime.parse(wallClock).toInstant(ZoneOffset.UTC))
    }
}
