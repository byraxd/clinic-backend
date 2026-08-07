package com.clinic.visittracker.it.e2e

import com.clinic.visittracker.it.BaseSpecification
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType

class VisitApiSpec extends BaseSpecification {

    static final String VISITS = '/api/v1/visits'

    // ---------- create ----------

    def 'creates a visit for an existing patient and returns 201 with UTC timestamps'() {
        given:
        stubPatientExists(45L)

        when: 'request sent with a +02:00 offset'
        def response = restTemplate.postForEntity(VISITS,
                createVisitBody(45L, '2026-09-01T12:00:00+02:00', '2026-09-01T12:30:00+02:00'), Map)

        then:
        response.statusCode.value() == 201
        with(response.body) {
            id != null
            patientId == 45
            doctorName == 'Dr. House'
            status == 'SCHEDULED'
            startTime == '2026-09-01T10:00:00Z'
            endTime == '2026-09-01T10:30:00Z'
            reason == 'checkup'
        }
        databaseHelper.countVisits() == 1
    }

    def 'unknown patient yields 422 with the contract error body and no row'() {
        given:
        stubPatientMissing(77L)

        when:
        def response = restTemplate.postForEntity(VISITS,
                createVisitBody(77L, '2026-09-01T10:00:00Z', '2026-09-01T10:30:00Z'), Map)

        then:
        response.statusCode.value() == 422
        with(response.body) {
            status == 422
            error == 'Unprocessable Entity'
            message == 'Patient 77 not found'
            path == VISITS
            timestamp != null
        }
        databaseHelper.countVisits() == 0
    }

    def 'invalid payload yields 400 with fieldErrors'() {
        when:
        def response = restTemplate.postForEntity(VISITS, [doctorName: '  '], Map)

        then:
        response.statusCode.value() == 400
        response.body.status == 400
        response.body.fieldErrors.collect { it.field }.toSet()
                .containsAll(['patientId', 'doctorName', 'startTime', 'endTime'])
    }

    def 'overlapping booking for the same patient yields 409, adjacent slot succeeds'() {
        given:
        stubPatientExists(45L)
        databaseHelper.insertVisitUtc(45L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00')

        when:
        def overlapping = restTemplate.postForEntity(VISITS,
                createVisitBody(45L, '2026-09-01T10:15:00Z', '2026-09-01T10:45:00Z'), Map)
        def adjacent = restTemplate.postForEntity(VISITS,
                createVisitBody(45L, '2026-09-01T10:30:00Z', '2026-09-01T11:00:00Z'), Map)

        then:
        overlapping.statusCode.value() == 409
        overlapping.body.error == 'Conflict'
        adjacent.statusCode.value() == 201
        databaseHelper.countVisits() == 2
    }

    // ---------- status transitions ----------

    def 'cancelling a scheduled visit succeeds and completing it afterwards conflicts'() {
        given:
        def id = databaseHelper.insertVisitUtc(45L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00')

        when:
        def cancelled = patchStatus(id, 'CANCELLED')

        then:
        cancelled.statusCode.value() == 200
        cancelled.body.status == 'CANCELLED'
        databaseHelper.visitStatus(id) == 'CANCELLED'

        when:
        def completed = patchStatus(id, 'COMPLETED')

        then:
        completed.statusCode.value() == 409
        completed.body.error == 'Conflict'
        databaseHelper.visitStatus(id) == 'CANCELLED'
    }

    def 'status update of a missing visit yields 404'() {
        when:
        def response = patchStatus(999_999L, 'COMPLETED')

        then:
        response.statusCode.value() == 404
        response.body.message == 'Visit 999999 not found'
    }

    // ---------- reads ----------

    def 'get by id returns the visit and 404 for unknown ids'() {
        given:
        def id = databaseHelper.insertVisitUtc(45L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00')

        expect:
        restTemplate.getForEntity("$VISITS/$id", Map).statusCode.value() == 200
        restTemplate.getForEntity("$VISITS/$id", Map).body.id == id

        and:
        def missing = restTemplate.getForEntity("$VISITS/999999", Map)
        missing.statusCode.value() == 404
        missing.body.status == 404
        missing.body.path == "$VISITS/999999"
    }

    def 'list filters by patient, status and date range with a correct total'() {
        given:
        databaseHelper.insertVisitUtc(45L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00', 'SCHEDULED')
        databaseHelper.insertVisitUtc(45L, 'Dr. House', '2026-09-02T10:00:00', '2026-09-02T10:30:00', 'COMPLETED')
        databaseHelper.insertVisitUtc(46L, 'Dr. Wilson', '2026-09-01T11:00:00', '2026-09-01T11:30:00', 'SCHEDULED')

        when:
        def all = restTemplate.getForEntity(VISITS, Map)
        def filtered = restTemplate.getForEntity(
                "$VISITS?patientId=45&status=SCHEDULED&from=2026-09-01T00:00:00Z&to=2026-09-01T23:59:59Z", Map)

        then:
        all.statusCode.value() == 200
        all.body.totalElements == 3
        all.body.items.size() == 3

        and:
        filtered.body.totalElements == 1
        filtered.body.items[0].patientId == 45
        filtered.body.items[0].status == 'SCHEDULED'
    }

    // ---------- helpers ----------

    private patchStatus(long id, String status) {
        def headers = new HttpHeaders(contentType: MediaType.APPLICATION_JSON)
        restTemplate.exchange("$VISITS/$id/status", HttpMethod.PATCH,
                new HttpEntity([status: status], headers), Map)
    }
}
