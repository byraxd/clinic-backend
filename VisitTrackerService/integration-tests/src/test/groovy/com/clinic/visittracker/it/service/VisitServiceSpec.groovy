package com.clinic.visittracker.it.service

import com.clinic.visittracker.entity.VisitStatus
import com.clinic.visittracker.exception.IllegalStatusTransitionException
import com.clinic.visittracker.exception.InvalidVisitTimeException
import com.clinic.visittracker.exception.PatientNotFoundException
import com.clinic.visittracker.exception.VisitNotFoundException
import com.clinic.visittracker.exception.VisitOverlapException
import com.clinic.visittracker.it.BaseSpecification
import com.clinic.visittracker.service.VisitService
import com.clinic.visittracker.service.dto.CreateVisitCommand
import com.clinic.visittracker.service.dto.VisitListQuery
import org.springframework.beans.factory.annotation.Autowired

import java.time.Instant

/**
 * Service-layer integration spec: drives the {@link VisitService} interface
 * directly against the real database (patient existence via the WireMock stub),
 * below the HTTP layer.
 */
class VisitServiceSpec extends BaseSpecification {

    @Autowired
    VisitService visitService

    def 'creates a SCHEDULED visit for an existing patient'() {
        given:
        stubPatientExists(7L)

        when:
        def visit = visitService.createVisit(command(7L, '2026-09-01T10:00:00Z', '2026-09-01T10:30:00Z'))

        then:
        visit.id() != null
        visit.status() == VisitStatus.SCHEDULED
        visit.startTime() == Instant.parse('2026-09-01T10:00:00Z')
        databaseHelper.countVisits() == 1
    }

    def 'unknown patient throws PatientNotFoundException and stores no row'() {
        given:
        stubPatientMissing(77L)

        when:
        visitService.createVisit(command(77L, '2026-09-01T10:00:00Z', '2026-09-01T10:30:00Z'))

        then:
        thrown(PatientNotFoundException)
        databaseHelper.countVisits() == 0
    }

    def 'end before start throws InvalidVisitTimeException before any downstream call'() {
        when:
        visitService.createVisit(command(7L, '2026-09-01T10:30:00Z', '2026-09-01T10:00:00Z'))

        then:
        thrown(InvalidVisitTimeException)
        patientStubRequestCount() == 0
        databaseHelper.countVisits() == 0
    }

    def 'overlapping window for the same patient throws VisitOverlapException'() {
        given:
        stubPatientExists(7L)
        databaseHelper.insertVisitUtc(7L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T11:00:00')

        when:
        visitService.createVisit(command(7L, '2026-09-01T10:30:00Z', '2026-09-01T11:30:00Z'))

        then:
        thrown(VisitOverlapException)
        databaseHelper.countVisits() == 1
    }

    def 'completing a scheduled visit persists the status and writes one outbox event'() {
        given:
        def id = databaseHelper.insertVisitUtc(7L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00')

        when:
        def completed = visitService.updateStatus(id, VisitStatus.COMPLETED)

        then:
        completed.status() == VisitStatus.COMPLETED
        databaseHelper.visitStatus(id) == 'COMPLETED'
        databaseHelper.countOutboxEvents() == 1
    }

    def 'cancelling a scheduled visit writes no outbox event'() {
        given:
        def id = databaseHelper.insertVisitUtc(7L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00')

        when:
        def cancelled = visitService.updateStatus(id, VisitStatus.CANCELLED)

        then:
        cancelled.status() == VisitStatus.CANCELLED
        databaseHelper.countOutboxEvents() == 0
    }

    def 'a terminal visit cannot transition again'() {
        given:
        def id = databaseHelper.insertVisitUtc(7L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00', 'CANCELLED')

        when:
        visitService.updateStatus(id, VisitStatus.COMPLETED)

        then:
        thrown(IllegalStatusTransitionException)
        databaseHelper.visitStatus(id) == 'CANCELLED'
    }

    def 'getVisit of a missing id throws VisitNotFoundException'() {
        when:
        visitService.getVisit(424242L)

        then:
        thrown(VisitNotFoundException)
    }

    def 'listVisits filters by patient and status with a correct total'() {
        given:
        databaseHelper.insertVisitUtc(7L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00')
        databaseHelper.insertVisitUtc(7L, 'Dr. House', '2026-09-02T10:00:00', '2026-09-02T10:30:00', 'COMPLETED')
        databaseHelper.insertVisitUtc(8L, 'Dr. Wilson', '2026-09-01T10:00:00', '2026-09-01T10:30:00')

        when:
        def page = visitService.listVisits(new VisitListQuery(0, 20, 7L, VisitStatus.SCHEDULED, null, null))

        then:
        page.totalElements() == 1
        page.items()*.patientId() == [7L]
    }

    private static CreateVisitCommand command(long patientId, String start, String end) {
        new CreateVisitCommand(patientId, 'Dr. House', Instant.parse(start), Instant.parse(end), 'checkup')
    }
}
