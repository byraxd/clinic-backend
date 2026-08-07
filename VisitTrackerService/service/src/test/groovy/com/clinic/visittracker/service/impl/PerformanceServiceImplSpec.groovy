package com.clinic.visittracker.service.impl

import com.clinic.visittracker.aop.PerformanceStatsRegistry
import spock.lang.Specification

class PerformanceServiceImplSpec extends Specification {

    def registry = new PerformanceStatsRegistry()
    def service = new PerformanceServiceImpl(registry)

    def 'exposes registry snapshots as dtos'() {
        given:
        registry.record('VisitServiceImpl.getVisit', 10)
        registry.record('VisitServiceImpl.getVisit', 20)

        when:
        def stats = service.getStats()

        then:
        stats.size() == 1
        with(stats[0]) {
            method() == 'VisitServiceImpl.getVisit'
            count() == 2
            totalMs() == 30
            avgMs() == 15.0d
            maxMs() == 20
        }
    }

    def 'reset clears the registry'() {
        given:
        registry.record('a.b', 1)

        when:
        service.resetStats()

        then:
        service.getStats().isEmpty()
    }
}
