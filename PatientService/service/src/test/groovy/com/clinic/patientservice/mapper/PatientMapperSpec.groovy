package com.clinic.patientservice.mapper

import com.clinic.patientservice.entity.Patient
import com.clinic.patientservice.service.dto.PatientDto
import spock.lang.Specification

import java.time.Instant
import java.time.LocalDate

class PatientMapperSpec extends Specification {

    PatientMapper mapper = new PatientMapperImpl()

    def "toDto copies every field"() {
        given:
        def entity = new Patient(7L, "Jane", "Doe", LocalDate.parse("1990-05-01"),
                "jane@example.com", "+380501112233", LocalDate.parse("2026-08-01"),
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"))

        when:
        def dto = mapper.toDto(entity)

        then:
        dto == new PatientDto(7L, "Jane", "Doe", LocalDate.parse("1990-05-01"),
                "jane@example.com", "+380501112233", LocalDate.parse("2026-08-01"),
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"))
    }

    def "toDto of null is null"() {
        expect:
        mapper.toDto(null) == null
    }

    def "toEntity copies user fields and leaves db-managed fields empty"() {
        given:
        def dto = new PatientDto(7L, "Jane", "Doe", LocalDate.parse("1990-05-01"),
                "jane@example.com", "+380501112233", LocalDate.parse("2026-08-01"),
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"))

        when:
        def entity = mapper.toEntity(dto)

        then:
        entity.firstName == "Jane"
        entity.lastName == "Doe"
        entity.dateOfBirth == LocalDate.parse("1990-05-01")
        entity.email == "jane@example.com"
        entity.phone == "+380501112233"
        and: "id, lastVisitDate and timestamps are owned by the DB, never mapped in"
        entity.id == null
        entity.lastVisitDate == null
        entity.createdAt == null
        entity.updatedAt == null
    }
}
