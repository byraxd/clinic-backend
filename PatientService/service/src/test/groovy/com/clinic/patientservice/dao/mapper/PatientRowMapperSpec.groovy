package com.clinic.patientservice.dao.mapper

import spock.lang.Specification

import java.sql.ResultSet
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

class PatientRowMapperSpec extends Specification {

    PatientRowMapper mapper = new PatientRowMapper()

    def "maps every column of a fully populated row"() {
        given:
        ResultSet rs = fullRow()

        when:
        def patient = mapper.mapRow(rs, 0)

        then:
        patient.id == 7L
        patient.firstName == "Jane"
        patient.lastName == "Doe"
        patient.dateOfBirth == LocalDate.parse("1990-05-01")
        patient.email == "jane@example.com"
        patient.phone == "+380501112233"
        patient.lastVisitDate == LocalDate.parse("2026-08-01")
        patient.createdAt == Instant.parse("2026-01-01T00:00:00Z")
        patient.updatedAt == Instant.parse("2026-02-01T00:00:00Z")
    }

    def "nullable last_visit_date column maps to a null field"() {
        given:
        ResultSet rs = fullRow(lastVisitDate: null)

        expect:
        mapper.mapRow(rs, 0).lastVisitDate == null
    }

    def "timestamps are converted from the driver's OffsetDateTime to Instant"() {
        given: "the database session may return a non-UTC offset"
        ResultSet rs = fullRow(createdAt: OffsetDateTime.parse("2026-01-01T02:00:00+02:00"))

        expect:
        mapper.mapRow(rs, 0).createdAt == Instant.parse("2026-01-01T00:00:00Z")
    }

    // --- fixtures ---

    private ResultSet fullRow(Map overrides = [:]) {
        def row = [
                lastVisitDate: LocalDate.parse("2026-08-01"),
                createdAt    : OffsetDateTime.parse("2026-01-01T00:00:00Z"),
                updatedAt    : OffsetDateTime.parse("2026-02-01T00:00:00Z"),
        ] + overrides
        return Stub(ResultSet) {
            getLong("id") >> 7L
            getString("first_name") >> "Jane"
            getString("last_name") >> "Doe"
            getObject("date_of_birth", LocalDate) >> LocalDate.parse("1990-05-01")
            getString("email") >> "jane@example.com"
            getString("phone") >> "+380501112233"
            getObject("last_visit_date", LocalDate) >> row.lastVisitDate
            getObject("created_at", OffsetDateTime) >> row.createdAt
            getObject("updated_at", OffsetDateTime) >> row.updatedAt
        }
    }
}
