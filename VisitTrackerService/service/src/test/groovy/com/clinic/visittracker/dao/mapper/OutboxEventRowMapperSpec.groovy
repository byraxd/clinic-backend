package com.clinic.visittracker.dao.mapper

import spock.lang.Specification

import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

class OutboxEventRowMapperSpec extends Specification {

    def mapper = new OutboxEventRowMapper()

    def 'maps every column, converting event_id to UUID and timestamps to instants'() {
        given:
        ResultSet rs = Stub {
            getLong('id') >> 3L
            getObject('event_id', UUID) >> UUID.fromString('11111111-1111-1111-1111-111111111111')
            getString('exchange') >> 'visit.events'
            getString('routing_key') >> 'visit.completed'
            getString('payload') >> '{"visitId":123}'
            getObject('created_at', OffsetDateTime) >> OffsetDateTime.of(2026, 8, 6, 16, 30, 0, 0, ZoneOffset.ofHours(2))
            getObject('published_at', OffsetDateTime) >> OffsetDateTime.of(2026, 8, 6, 14, 31, 0, 0, ZoneOffset.UTC)
        }

        when:
        def event = mapper.mapRow(rs, 0)

        then:
        event.id == 3L
        event.eventId == UUID.fromString('11111111-1111-1111-1111-111111111111')
        event.exchange == 'visit.events'
        event.routingKey == 'visit.completed'
        event.payload == '{"visitId":123}'
        event.createdAt == Instant.parse('2026-08-06T14:30:00Z')
        event.publishedAt == Instant.parse('2026-08-06T14:31:00Z')
    }

    def 'an unpublished row maps published_at to null'() {
        given:
        ResultSet rs = Stub {
            getLong('id') >> 3L
            getObject('event_id', UUID) >> UUID.fromString('22222222-2222-2222-2222-222222222222')
            getString('exchange') >> 'visit.events'
            getString('routing_key') >> 'visit.completed'
            getString('payload') >> '{}'
            getObject('created_at', OffsetDateTime) >> OffsetDateTime.of(2026, 8, 6, 14, 30, 0, 0, ZoneOffset.UTC)
            getObject('published_at', OffsetDateTime) >> null
        }

        expect:
        mapper.mapRow(rs, 0).publishedAt == null
    }
}
