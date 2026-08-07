package com.clinic.doctorservice.dao.mapper

import spock.lang.Specification

import java.sql.ResultSet
import java.time.Instant
import java.time.OffsetDateTime

class DoctorRowMapperSpec extends Specification {

    DoctorRowMapper mapper = new DoctorRowMapper()

    def "maps every column of a fully populated row"() {
        given:
        ResultSet rs = fullRow()

        when:
        def doctor = mapper.mapRow(rs, 0)

        then:
        doctor.id == 7L
        doctor.firstName == "Jane"
        doctor.lastName == "Doe"
        doctor.specialization == "Cardiology"
        doctor.email == "jane@example.com"
        doctor.phone == "+380501112233"
        doctor.createdAt == Instant.parse("2026-01-01T00:00:00Z")
        doctor.updatedAt == Instant.parse("2026-02-01T00:00:00Z")
    }

    def "nullable phone column maps to a null field"() {
        given:
        ResultSet rs = fullRow(phone: null)

        expect:
        mapper.mapRow(rs, 0).phone == null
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
                phone    : "+380501112233",
                createdAt: OffsetDateTime.parse("2026-01-01T00:00:00Z"),
                updatedAt: OffsetDateTime.parse("2026-02-01T00:00:00Z"),
        ] + overrides
        return Stub(ResultSet) {
            getLong("id") >> 7L
            getString("first_name") >> "Jane"
            getString("last_name") >> "Doe"
            getString("specialization") >> "Cardiology"
            getString("email") >> "jane@example.com"
            getString("phone") >> row.phone
            getObject("created_at", OffsetDateTime) >> row.createdAt
            getObject("updated_at", OffsetDateTime) >> row.updatedAt
        }
    }
}
