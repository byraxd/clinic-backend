package com.clinic.patientservice.it.e2e

import com.clinic.patientservice.controller.ApiPaths
import com.clinic.patientservice.it.BaseSpecification
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus

class PerformanceApiSpec extends BaseSpecification {

    @Autowired
    TestRestTemplate restTemplate

    def "performance endpoint aggregates timed calls and can be reset"() {
        given: "a clean registry and some traffic through controller, service and dao layers"
        restTemplate.exchange(ApiPaths.PerformancePaths.PERFORMANCE, HttpMethod.DELETE, null, Void)
        restTemplate.getForEntity(ApiPaths.PatientPaths.PATIENTS, Map)
        restTemplate.getForEntity(ApiPaths.PatientPaths.PATIENTS, Map)

        when:
        def stats = restTemplate.getForEntity(ApiPaths.PerformancePaths.PERFORMANCE, List)

        then:
        def listStat = stats.body.find { it.method.contains("PatientController.getPatients") }
        listStat.count >= 2
        listStat.totalMs >= 0
        stats.body.any { it.method.contains("PatientDaoJdbc") || it.method.contains("PatientDao") }

        when:
        def reset = restTemplate.exchange(ApiPaths.PerformancePaths.PERFORMANCE, HttpMethod.DELETE, null, Void)
        def afterReset = restTemplate.getForEntity(ApiPaths.PerformancePaths.PERFORMANCE, List)

        then:
        reset.statusCode == HttpStatus.NO_CONTENT
        afterReset.body.findAll { it.method.contains("PatientController.getPatients") }.isEmpty()
    }
}
