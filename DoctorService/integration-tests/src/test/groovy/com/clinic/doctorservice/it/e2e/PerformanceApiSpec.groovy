package com.clinic.doctorservice.it.e2e

import com.clinic.doctorservice.controller.ApiPaths
import com.clinic.doctorservice.it.BaseSpecification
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
        restTemplate.getForEntity(ApiPaths.DoctorPaths.DOCTORS, Map)
        restTemplate.getForEntity(ApiPaths.DoctorPaths.DOCTORS, Map)

        when:
        def stats = restTemplate.getForEntity(ApiPaths.PerformancePaths.PERFORMANCE, List)

        then:
        def listStat = stats.body.find { it.method.contains("DoctorController.getDoctors") }
        listStat.count >= 2
        listStat.totalMs >= 0
        stats.body.any { it.method.contains("DoctorDaoJdbc") || it.method.contains("DoctorDao") }

        when:
        def reset = restTemplate.exchange(ApiPaths.PerformancePaths.PERFORMANCE, HttpMethod.DELETE, null, Void)
        def afterReset = restTemplate.getForEntity(ApiPaths.PerformancePaths.PERFORMANCE, List)

        then:
        reset.statusCode == HttpStatus.NO_CONTENT
        afterReset.body.findAll { it.method.contains("DoctorController.getDoctors") }.isEmpty()
    }
}
