package com.clinic.visittracker.mapper

import com.clinic.visittracker.controller.dto.CreateVisitRequest
import com.clinic.visittracker.entity.Visit
import com.clinic.visittracker.entity.VisitStatus
import com.clinic.visittracker.service.dto.VisitDto
import com.clinic.visittracker.service.dto.VisitPageDto
import spock.lang.Specification

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

class VisitMappersSpec extends Specification {

    def dtoMapper = new VisitDtoMapperImpl()
    def responseMapper = new VisitResponseMapperImpl()

    def 'entity maps to service dto field by field'() {
        given:
        def visit = Visit.builder()
                .id(1L).patientId(45L).doctorName('Dr. House')
                .startTime(Instant.parse('2026-09-01T10:00:00Z'))
                .endTime(Instant.parse('2026-09-01T10:30:00Z'))
                .status(VisitStatus.SCHEDULED).reason('checkup')
                .createdAt(Instant.parse('2026-08-01T00:00:00Z'))
                .updatedAt(Instant.parse('2026-08-02T00:00:00Z'))
                .build()

        when:
        def dto = dtoMapper.toDto(visit)

        then:
        dto == new VisitDto(1L, 45L, 'Dr. House',
                Instant.parse('2026-09-01T10:00:00Z'), Instant.parse('2026-09-01T10:30:00Z'),
                VisitStatus.SCHEDULED, 'checkup',
                Instant.parse('2026-08-01T00:00:00Z'), Instant.parse('2026-08-02T00:00:00Z'))
    }

    def 'request offsets are normalized to UTC instants in the command'() {
        given: '10:00 at +02:00 is 08:00 UTC'
        def request = new CreateVisitRequest(45L, 'Dr. House',
                OffsetDateTime.parse('2026-09-01T10:00:00+02:00'),
                OffsetDateTime.parse('2026-09-01T10:30:00+02:00'), 'checkup')

        when:
        def command = responseMapper.toCommand(request)

        then:
        command.startTime() == Instant.parse('2026-09-01T08:00:00Z')
        command.endTime() == Instant.parse('2026-09-01T08:30:00Z')
        command.patientId() == 45L
        command.doctorName() == 'Dr. House'
        command.reason() == 'checkup'
    }

    def 'dto instants are rendered as UTC offset date times in the response'() {
        given:
        def dto = new VisitDto(1L, 45L, 'Dr. House',
                Instant.parse('2026-09-01T08:00:00Z'), Instant.parse('2026-09-01T08:30:00Z'),
                VisitStatus.SCHEDULED, null,
                Instant.parse('2026-08-01T00:00:00Z'), Instant.parse('2026-08-01T00:00:00Z'))

        when:
        def response = responseMapper.toResponse(dto)

        then:
        response.startTime() == OffsetDateTime.of(2026, 9, 1, 8, 0, 0, 0, ZoneOffset.UTC)
        response.endTime() == OffsetDateTime.of(2026, 9, 1, 8, 30, 0, 0, ZoneOffset.UTC)
        response.startTime().offset == ZoneOffset.UTC
        response.status() == VisitStatus.SCHEDULED
        response.reason() == null
    }

    def 'page dto maps items and metadata'() {
        given:
        def dto = new VisitDto(1L, 45L, 'Dr. House',
                Instant.parse('2026-09-01T08:00:00Z'), Instant.parse('2026-09-01T08:30:00Z'),
                VisitStatus.SCHEDULED, null, null, null)

        when:
        def page = responseMapper.toPageResponse(new VisitPageDto([dto], 2, 10, 21L))

        then:
        page.items().size() == 1
        page.items()[0].id() == 1L
        page.page() == 2
        page.size() == 10
        page.totalElements() == 21L
    }

    def 'null timestamps stay null in both directions'() {
        expect:
        responseMapper.toInstant(null) == null
        responseMapper.toUtcOffset(null) == null
    }
}
