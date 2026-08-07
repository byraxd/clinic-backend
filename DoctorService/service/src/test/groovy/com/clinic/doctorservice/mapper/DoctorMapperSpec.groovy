package com.clinic.doctorservice.mapper

import com.clinic.doctorservice.entity.Doctor
import com.clinic.doctorservice.service.dto.DoctorDto
import spock.lang.Specification

import java.time.Instant

class DoctorMapperSpec extends Specification {

    DoctorMapper mapper = new DoctorMapperImpl()

    def "toDto copies every field"() {
        given:
        def entity = new Doctor(7L, "Jane", "Doe", "Cardiology",
                "jane@example.com", "+380501112233",
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"))

        when:
        def dto = mapper.toDto(entity)

        then:
        dto == new DoctorDto(7L, "Jane", "Doe", "Cardiology",
                "jane@example.com", "+380501112233",
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"))
    }

    def "toDto of null is null"() {
        expect:
        mapper.toDto(null) == null
    }

    def "toEntity copies user fields and leaves db-managed fields empty"() {
        given:
        def dto = new DoctorDto(7L, "Jane", "Doe", "Cardiology",
                "jane@example.com", "+380501112233",
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"))

        when:
        def entity = mapper.toEntity(dto)

        then:
        entity.firstName == "Jane"
        entity.lastName == "Doe"
        entity.specialization == "Cardiology"
        entity.email == "jane@example.com"
        entity.phone == "+380501112233"
        and: "id and timestamps are owned by the DB, never mapped in"
        entity.id == null
        entity.createdAt == null
        entity.updatedAt == null
    }
}
