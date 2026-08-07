package com.clinic.visittracker.it.e2e

import com.clinic.visittracker.it.BaseSpecification
import io.github.resilience4j.circuitbreaker.CircuitBreaker

class CircuitBreakerSpec extends BaseSpecification {

    static final String VISITS = '/api/v1/visits'

    def 'visit creation fails fast with 503 while PatientService is down, and the circuit opens'() {
        given: 'PatientService replies 500 to everything'
        stubPatientServiceFailing(66L)
        def body = createVisitBody(66L, '2026-09-01T10:00:00Z', '2026-09-01T10:30:00Z')

        when: 'enough failing calls to trip the breaker (min-calls=4, 3 retry attempts each)'
        def responses = (1..3).collect { restTemplate.postForEntity(VISITS, body, Map) }

        then: 'every attempt is a clear 503, nothing hangs, nothing is persisted'
        responses.every { it.statusCode.value() == 503 }
        with(responses.first().body) {
            status == 503
            error == 'Service Unavailable'
            message.contains('unavailable')
            path == VISITS
        }
        databaseHelper.countVisits() == 0

        and: 'the breaker is now open'
        circuitBreakerRegistry.circuitBreaker('patientService').state == CircuitBreaker.State.OPEN

        when: 'more requests arrive while the circuit is open'
        def requestsBeforeOpenCalls = patientStubRequestCount()
        def failFast = (1..2).collect { restTemplate.postForEntity(VISITS, body, Map) }

        then: 'they are rejected with 503 without touching the downstream (fail fast)'
        failFast.every { it.statusCode.value() == 503 }
        patientStubRequestCount() == requestsBeforeOpenCalls
    }

    def 'a healthy downstream keeps creation working (breaker stays closed)'() {
        given:
        stubPatientExists(45L)

        when:
        def response = restTemplate.postForEntity(VISITS,
                createVisitBody(45L, '2026-09-01T10:00:00Z', '2026-09-01T10:30:00Z'), Map)

        then:
        response.statusCode.value() == 201
        circuitBreakerRegistry.circuitBreaker('patientService').state == CircuitBreaker.State.CLOSED
    }
}
