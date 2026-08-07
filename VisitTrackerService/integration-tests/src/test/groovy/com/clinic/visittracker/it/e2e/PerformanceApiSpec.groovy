package com.clinic.visittracker.it.e2e

import com.clinic.visittracker.controller.ApiPaths
import com.clinic.visittracker.it.BaseSpecification
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus

class PerformanceApiSpec extends BaseSpecification {

    def 'performance endpoint aggregates timed calls and can be reset'() {
        given: 'a clean registry and some traffic through controller, service and dao layers'
        restTemplate.exchange(ApiPaths.PerformancePaths.PERFORMANCE, HttpMethod.DELETE, null, Void)
        restTemplate.getForEntity(ApiPaths.VisitPaths.VISITS, Map)
        restTemplate.getForEntity(ApiPaths.VisitPaths.VISITS, Map)

        when:
        def stats = restTemplate.getForEntity(ApiPaths.PerformancePaths.PERFORMANCE, List)

        then: 'every timed layer of the list call shows up with sane aggregates'
        def listStat = stats.body.find { it.method.contains('VisitController.listVisits') }
        listStat.count >= 2
        listStat.totalMs >= 0
        listStat.avgMs >= 0
        listStat.maxMs >= 0
        stats.body.any { it.method.contains('VisitServiceImpl') }
        stats.body.any { it.method.contains('VisitDaoJdbc') }

        when:
        def reset = restTemplate.exchange(ApiPaths.PerformancePaths.PERFORMANCE, HttpMethod.DELETE, null, Void)
        def afterReset = restTemplate.getForEntity(ApiPaths.PerformancePaths.PERFORMANCE, List)

        then:
        reset.statusCode == HttpStatus.NO_CONTENT
        afterReset.body.findAll { it.method.contains('VisitController.listVisits') }.isEmpty()
    }
}
