package com.clinic.visittracker.it.e2e

import com.clinic.visittracker.it.BaseSpecification
import org.springframework.http.HttpStatus

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

/**
 * Proves the advisory-lock + {@code SELECT ... FOR UPDATE} strategy end-to-end:
 * N simultaneous bookings of the same window for one patient must yield exactly
 * one 201 and N-1 409s, with exactly one row persisted.
 */
class OverlapRaceSpec extends BaseSpecification {

    static final String VISITS = '/api/v1/visits'
    static final int CONCURRENCY = 6

    def 'concurrent double-booking of the same window creates exactly one visit'() {
        given:
        stubPatientExists(45L)
        def startSignal = new CountDownLatch(1)
        def body = createVisitBody(45L, '2026-09-01T10:00:00Z', '2026-09-01T10:30:00Z')

        when: 'all requests fire simultaneously'
        List<HttpStatus> statuses
        def executor = Executors.newFixedThreadPool(CONCURRENCY)
        try {
            def futures = (1..CONCURRENCY).collect {
                executor.submit({
                    startSignal.await()
                    (HttpStatus) restTemplate.postForEntity(VISITS, body, Map).statusCode
                } as java.util.concurrent.Callable<HttpStatus>)
            }
            startSignal.countDown()
            statuses = futures*.get()
        } finally {
            executor.shutdown()
        }

        then: 'full outcome distribution, not just the winner'
        statuses.count { it == HttpStatus.CREATED } == 1
        statuses.count { it == HttpStatus.CONFLICT } == CONCURRENCY - 1

        and: 'final DB state'
        databaseHelper.countVisits() == 1
    }

    def 'concurrent bookings of disjoint windows all succeed'() {
        given:
        stubPatientExists(45L)
        def startSignal = new CountDownLatch(1)

        when:
        List<HttpStatus> statuses
        def executor = Executors.newFixedThreadPool(4)
        try {
            def futures = (0..3).collect { i ->
                def body = createVisitBody(45L,
                        "2026-09-01T1${i}:00:00Z", "2026-09-01T1${i}:30:00Z")
                executor.submit({
                    startSignal.await()
                    (HttpStatus) restTemplate.postForEntity(VISITS, body, Map).statusCode
                } as java.util.concurrent.Callable<HttpStatus>)
            }
            startSignal.countDown()
            statuses = futures*.get()
        } finally {
            executor.shutdown()
        }

        then:
        statuses.every { it == HttpStatus.CREATED }
        databaseHelper.countVisits() == 4
    }
}
