package com.clinic.visittracker.dao.mapper

import com.clinic.visittracker.entity.VisitStatus
import spock.lang.Specification

import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset

class VisitRowMapperSpec extends Specification {

    def mapper = new VisitRowMapper()

    def 'maps every column, converting timestamps to instants and status to the enum'() {
        given: 'timestamps come back from the driver as OffsetDateTime in some zone'
        ResultSet rs = Stub {
            getLong('id') >> 7L
            getLong('patient_id') >> 45L
            getString('doctor_name') >> 'Dr. House'
            getObject('start_time', OffsetDateTime) >> OffsetDateTime.of(2026, 9, 1, 12, 0, 0, 0, ZoneOffset.ofHours(2))
            getObject('end_time', OffsetDateTime) >> OffsetDateTime.of(2026, 9, 1, 12, 30, 0, 0, ZoneOffset.ofHours(2))
            getString('status') >> 'COMPLETED'
            getString('reason') >> 'checkup'
            getObject('created_at', OffsetDateTime) >> OffsetDateTime.of(2026, 8, 1, 0, 0, 0, 0, ZoneOffset.UTC)
            getObject('updated_at', OffsetDateTime) >> OffsetDateTime.of(2026, 8, 2, 0, 0, 0, 0, ZoneOffset.UTC)
        }

        when:
        def visit = mapper.mapRow(rs, 0)

        then:
        visit.id == 7L
        visit.patientId == 45L
        visit.doctorName == 'Dr. House'
        visit.startTime == Instant.parse('2026-09-01T10:00:00Z')
        visit.endTime == Instant.parse('2026-09-01T10:30:00Z')
        visit.status == VisitStatus.COMPLETED
        visit.reason == 'checkup'
        visit.createdAt == Instant.parse('2026-08-01T00:00:00Z')
        visit.updatedAt == Instant.parse('2026-08-02T00:00:00Z')
    }

    def 'nullable columns (reason, timestamps) map to null'() {
        given:
        ResultSet rs = Stub {
            getLong('id') >> 7L
            getLong('patient_id') >> 45L
            getString('doctor_name') >> 'Dr. House'
            getObject('start_time', OffsetDateTime) >> OffsetDateTime.of(2026, 9, 1, 10, 0, 0, 0, ZoneOffset.UTC)
            getObject('end_time', OffsetDateTime) >> null
            getString('status') >> 'SCHEDULED'
            getString('reason') >> null
            getObject('created_at', OffsetDateTime) >> null
            getObject('updated_at', OffsetDateTime) >> null
        }

        when:
        def visit = mapper.mapRow(rs, 0)

        then:
        visit.endTime == null
        visit.reason == null
        visit.createdAt == null
        visit.updatedAt == null
        visit.status == VisitStatus.SCHEDULED
    }
}
