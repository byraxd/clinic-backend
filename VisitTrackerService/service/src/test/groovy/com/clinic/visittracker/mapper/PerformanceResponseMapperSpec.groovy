package com.clinic.visittracker.mapper

import com.clinic.visittracker.controller.dto.MethodPerformanceResponse
import com.clinic.visittracker.service.dto.MethodPerformanceDto
import spock.lang.Specification

class PerformanceResponseMapperSpec extends Specification {

    def mapper = new PerformanceResponseMapperImpl()

    def 'maps each dto to a response field by field, preserving order'() {
        given:
        def stats = [
                new MethodPerformanceDto('VisitService.createVisit', 10L, 250L, 25.0d, 90L),
                new MethodPerformanceDto('VisitService.getVisit', 3L, 12L, 4.0d, 7L)]

        when:
        def responses = mapper.toResponses(stats)

        then:
        responses == [
                new MethodPerformanceResponse('VisitService.createVisit', 10L, 250L, 25.0d, 90L),
                new MethodPerformanceResponse('VisitService.getVisit', 3L, 12L, 4.0d, 7L)]
    }

    def 'an empty list maps to an empty list'() {
        expect:
        mapper.toResponses([]) == []
    }

    def 'null maps to null'() {
        expect:
        mapper.toResponses(null) == null
    }
}
