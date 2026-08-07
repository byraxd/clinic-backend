package com.clinic.patientservice.service.impl

import com.clinic.patientservice.aop.MethodStatsRegistry
import com.clinic.patientservice.service.dto.MethodStatsDto
import spock.lang.Specification

class PerformanceStatsServiceImplSpec extends Specification {

    // real registry: the dto translation over its snapshot is the behavior under test
    MethodStatsRegistry registry = new MethodStatsRegistry()

    PerformanceStatsServiceImpl service = new PerformanceStatsServiceImpl(registry)

    def "getStats translates every snapshot entry into a dto field by field"() {
        given:
        registry.record("PatientDao.findById(..)", 5)
        registry.record("PatientDao.findById(..)", 15)

        expect:
        service.getStats() == [new MethodStatsDto("PatientDao.findById(..)", 2, 20, 10.0d, 15)]
    }

    def "getStats preserves the registry's method-name ordering"() {
        given:
        registry.record("b()", 1)
        registry.record("a()", 1)

        expect:
        service.getStats()*.method() == ["a()", "b()"]
    }

    def "getStats is empty when nothing was recorded"() {
        expect:
        service.getStats().isEmpty()
    }

    def "reset clears the underlying registry"() {
        given:
        registry.record("PatientDao.findById(..)", 5)

        when:
        service.reset()

        then:
        service.getStats().isEmpty()
    }
}
