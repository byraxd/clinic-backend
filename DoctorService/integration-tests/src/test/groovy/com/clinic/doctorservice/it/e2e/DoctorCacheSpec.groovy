package com.clinic.doctorservice.it.e2e

import com.clinic.doctorservice.controller.ApiPaths
import com.clinic.doctorservice.it.BaseSpecification
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.http.HttpEntity
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus

class DoctorCacheSpec extends BaseSpecification {

    @Autowired
    TestRestTemplate restTemplate

    def "get-by-id is cache-aside: a direct DB change is invisible until eviction"() {
        given:
        def id = databaseHelper.insertDoctor("Cached", "Doe", "cached@example.com")

        when: "first read populates the Redis cache"
        def first = restTemplate.getForEntity("${ApiPaths.DoctorPaths.DOCTORS}/${id}", Map)

        and: "the row changes behind the cache's back"
        databaseHelper.setFirstNameDirectly(id, "ChangedInDb")
        def second = restTemplate.getForEntity("${ApiPaths.DoctorPaths.DOCTORS}/${id}", Map)

        then: "the stale cached value is served"
        first.body.firstName == "Cached"
        second.body.firstName == "Cached"
    }

    def "update through the API evicts the cache entry"() {
        given:
        def id = databaseHelper.insertDoctor("Before", "Doe", "evict@example.com")
        restTemplate.getForEntity("${ApiPaths.DoctorPaths.DOCTORS}/${id}", Map) // populate cache

        when:
        restTemplate.exchange("${ApiPaths.DoctorPaths.DOCTORS}/${id}", HttpMethod.PUT, new HttpEntity([
                firstName     : "After",
                lastName      : "Doe",
                specialization: "Cardiology",
                email         : "evict@example.com",
                phone         : "+380501112233",
        ]), Map)

        then:
        restTemplate.getForEntity("${ApiPaths.DoctorPaths.DOCTORS}/${id}", Map).body.firstName == "After"
    }

    def "delete through the API evicts the cache entry"() {
        given:
        def id = databaseHelper.insertDoctor("Doomed", "Doe", "doomed@example.com")
        restTemplate.getForEntity("${ApiPaths.DoctorPaths.DOCTORS}/${id}", Map) // populate cache

        when:
        restTemplate.exchange("${ApiPaths.DoctorPaths.DOCTORS}/${id}", HttpMethod.DELETE, null, Map)

        then: "a cached copy must not resurrect the deleted doctor"
        restTemplate.getForEntity("${ApiPaths.DoctorPaths.DOCTORS}/${id}", Map).statusCode == HttpStatus.NOT_FOUND
    }
}
