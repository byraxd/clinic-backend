package com.clinic.patientservice.dao.jdbc;

import com.clinic.patientservice.dao.ProcessedEventDao;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ProcessedEventDaoJdbc implements ProcessedEventDao {

    // ON CONFLICT DO NOTHING makes the idempotency check atomic: exactly one delivery
    // of a given eventId gets update-count 1, every redelivery gets 0.
    private static final String MARK_PROCESSED_SQL = """
            INSERT INTO processed_event (event_id)
            VALUES (:eventId)
            ON CONFLICT (event_id) DO NOTHING""";

    private final NamedParameterJdbcTemplate jdbcTemplate;

    @Override
    public boolean markProcessed(UUID eventId) {
        return jdbcTemplate.update(MARK_PROCESSED_SQL, new MapSqlParameterSource("eventId", eventId)) == 1;
    }
}
