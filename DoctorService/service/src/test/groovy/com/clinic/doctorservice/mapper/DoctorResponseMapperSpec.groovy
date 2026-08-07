package com.clinic.doctorservice.mapper

import com.clinic.doctorservice.controller.dto.DoctorRequest
import com.clinic.doctorservice.controller.dto.DoctorResponse
import com.clinic.doctorservice.service.dto.DoctorDto
import spock.lang.Specification

import java.time.Instant

class DoctorResponseMapperSpec extends Specification {

    DoctorResponseMapper mapper = new DoctorResponseMapperImpl()

    def "toResponse copies every field of the service dto"() {
        given:
        def dto = new DoctorDto(7L, "Jane", "Doe", "Cardiology",
                "jane@example.com", "+380501112233",
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"))

        expect:
        mapper.toResponse(dto) == new DoctorResponse(7L, "Jane", "Doe", "Cardiology",
                "jane@example.com", "+380501112233",
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"))
    }

    def "toDto maps request fields and leaves server-owned fields null"() {
        given:
        def request = new DoctorRequest("Jane", "Doe", "Cardiology",
                "jane@example.com", "+380501112233")

        when:
        def dto = mapper.toDto(request)

        then:
        dto.firstName() == "Jane"
        dto.lastName() == "Doe"
        dto.specialization() == "Cardiology"
        dto.email() == "jane@example.com"
        dto.phone() == "+380501112233"
        dto.id() == null
        dto.createdAt() == null
        dto.updatedAt() == null
    }
}
