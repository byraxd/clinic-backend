package com.clinic.patientservice.mapper

import com.clinic.patientservice.controller.dto.PatientRequest
import com.clinic.patientservice.controller.dto.PatientResponse
import com.clinic.patientservice.service.dto.PatientDto
import spock.lang.Specification

import java.time.Instant
import java.time.LocalDate

class PatientResponseMapperSpec extends Specification {

    PatientResponseMapper mapper = new PatientResponseMapperImpl()

    def "toResponse copies every field of the service dto"() {
        given:
        def dto = new PatientDto(7L, "Jane", "Doe", LocalDate.parse("1990-05-01"),
                "jane@example.com", "+380501112233", LocalDate.parse("2026-08-01"),
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"))

        expect:
        mapper.toResponse(dto) == new PatientResponse(7L, "Jane", "Doe", LocalDate.parse("1990-05-01"),
                "jane@example.com", "+380501112233", LocalDate.parse("2026-08-01"),
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"))
    }

    def "toDto maps request fields and leaves server-owned fields null"() {
        given:
        def request = new PatientRequest("Jane", "Doe", LocalDate.parse("1990-05-01"),
                "jane@example.com", "+380501112233")

        when:
        def dto = mapper.toDto(request)

        then:
        dto.firstName() == "Jane"
        dto.lastName() == "Doe"
        dto.dateOfBirth() == LocalDate.parse("1990-05-01")
        dto.email() == "jane@example.com"
        dto.phone() == "+380501112233"
        dto.id() == null
        dto.lastVisitDate() == null
        dto.createdAt() == null
        dto.updatedAt() == null
    }
}
