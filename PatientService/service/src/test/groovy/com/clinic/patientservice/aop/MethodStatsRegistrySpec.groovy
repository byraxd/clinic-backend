package com.clinic.patientservice.aop

import spock.lang.Specification

class MethodStatsRegistrySpec extends Specification {

    MethodStatsRegistry registry = new MethodStatsRegistry()

    def "stats accumulate count, total, average and max across calls"() {
        when:
        registry.record("PatientDao.findById(..)", 5)
        registry.record("PatientDao.findById(..)", 15)
        registry.record("PatientController.getById(..)", 1)

        then:
        def byMethod = registry.snapshot().collectEntries { [it.method(), it] }
        with(byMethod["PatientDao.findById(..)"]) {
            count() == 2
            totalMs() == 20
            avgMs() == 10.0d
            maxMs() == 15
        }
        with(byMethod["PatientController.getById(..)"]) {
            count() == 1
            totalMs() == 1
            maxMs() == 1
        }
    }

    def "snapshot is sorted by method name"() {
        given:
        registry.record("b()", 1)
        registry.record("a()", 1)

        expect:
        registry.snapshot()*.method() == ["a()", "b()"]
    }

    def "reset clears all accumulated stats"() {
        given:
        registry.record("PatientDao.findById(..)", 5)

        when:
        registry.reset()

        then:
        registry.snapshot().isEmpty()
    }

    def "concurrent recording loses no samples"() {
        when:
        def threads = (1..8).collect { n ->
            Thread.start { 1000.times { registry.record("hot()", 1) } }
        }
        threads*.join()

        then:
        with(registry.snapshot().find { it.method() == "hot()" }) {
            count() == 8000
            totalMs() == 8000
        }
    }
}
