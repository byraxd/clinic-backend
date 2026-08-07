package com.clinic.patientservice.mapper

import com.clinic.patientservice.controller.dto.MethodStatsResponse
import com.clinic.patientservice.service.dto.MethodStatsDto
import spock.lang.Specification

class PerformanceResponseMapperSpec extends Specification {

    PerformanceResponseMapper mapper = new PerformanceResponseMapperImpl()

    def "toResponse copies every field of the stats dto"() {
        given:
        def dto = new MethodStatsDto("PatientDao.findById(..)", 4, 20, 5.0d, 12)

        expect:
        mapper.toResponse(dto) == new MethodStatsResponse("PatientDao.findById(..)", 4, 20, 5.0d, 12)
    }

    def "toResponses maps each dto and preserves order"() {
        given:
        def dtos = [
                new MethodStatsDto("a()", 1, 1, 1.0d, 1),
                new MethodStatsDto("b()", 2, 10, 5.0d, 8),
        ]

        when:
        def responses = mapper.toResponses(dtos)

        then:
        responses*.method() == ["a()", "b()"]
        responses[1] == new MethodStatsResponse("b()", 2, 10, 5.0d, 8)
    }

    def "toResponses of an empty list is an empty list"() {
        expect:
        mapper.toResponses([]).isEmpty()
    }
}
