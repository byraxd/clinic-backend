package com.clinic.visittracker.service.impl

import com.clinic.visittracker.client.PatientGateway
import com.clinic.visittracker.dao.OutboxEventDao
import com.clinic.visittracker.dao.VisitDao
import com.clinic.visittracker.dao.VisitSearchCriteria
import com.clinic.visittracker.entity.OutboxEvent
import com.clinic.visittracker.entity.Visit
import com.clinic.visittracker.entity.VisitStatus
import com.clinic.visittracker.exception.IllegalStatusTransitionException
import com.clinic.visittracker.exception.InvalidVisitTimeException
import com.clinic.visittracker.exception.PatientNotFoundException
import com.clinic.visittracker.exception.VisitNotFoundException
import com.clinic.visittracker.exception.VisitOverlapException
import com.clinic.visittracker.mapper.VisitDtoMapperImpl
import com.clinic.visittracker.messaging.VisitEventsTopology
import com.clinic.visittracker.service.dto.CreateVisitCommand
import com.clinic.visittracker.service.dto.VisitListQuery
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import groovy.json.JsonSlurper
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionStatus
import org.springframework.transaction.support.TransactionTemplate
import spock.lang.Specification

import java.time.Instant

class VisitServiceImplSpec extends Specification {

    VisitDao visitDao = Mock()
    OutboxEventDao outboxEventDao = Mock()
    PatientGateway patientGateway = Mock()

    def txManager = Stub(PlatformTransactionManager) { getTransaction(_) >> Stub(TransactionStatus) }
    def service = new VisitServiceImpl(visitDao, outboxEventDao, patientGateway,
            new VisitDtoMapperImpl(),
            // mirrors Spring Boot's auto-configured mapper: ISO-8601 strings for java.time
            new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS),
            new TransactionTemplate(txManager))

    static final Instant START = Instant.parse('2026-09-01T10:00:00Z')
    static final Instant END = Instant.parse('2026-09-01T10:30:00Z')

    // ---------- visit creation ----------

    def 'creates a SCHEDULED visit after patient check, lock and overlap check'() {
        given:
        def command = new CreateVisitCommand(45L, 'Dr. House', START, END, 'checkup')

        when:
        def result = service.createVisit(command)

        then: 'patient existence is verified first'
        1 * patientGateway.ensurePatientExists(45L)

        then: 'the per-patient lock is taken before the overlap check'
        1 * visitDao.acquirePatientBookingLock(45L)

        then:
        1 * visitDao.hasOverlappingVisitForUpdate(45L, START, END) >> false
        1 * visitDao.insert(_ as Visit) >> { Visit v -> v.id = 123L; v }

        and:
        result.id() == 123L
        result.patientId() == 45L
        result.status() == VisitStatus.SCHEDULED
        result.startTime() == START
        result.endTime() == END
    }

    def 'rejects a visit whose end is not after its start'() {
        when:
        service.createVisit(new CreateVisitCommand(45L, 'Dr. House', START, badEnd, null))

        then:
        thrown(InvalidVisitTimeException)
        0 * patientGateway._
        0 * visitDao._

        where:
        badEnd << [Instant.parse('2026-09-01T10:00:00Z'), Instant.parse('2026-09-01T09:00:00Z')]
    }

    def 'propagates unknown patient and never inserts'() {
        given:
        patientGateway.ensurePatientExists(45L) >> { throw new PatientNotFoundException(45L) }

        when:
        service.createVisit(new CreateVisitCommand(45L, 'Dr. House', START, END, null))

        then:
        thrown(PatientNotFoundException)
        0 * visitDao.insert(_)
    }

    def 'rejects an overlapping visit with a conflict and never inserts'() {
        given:
        visitDao.hasOverlappingVisitForUpdate(45L, START, END) >> true

        when:
        service.createVisit(new CreateVisitCommand(45L, 'Dr. House', START, END, null))

        then:
        thrown(VisitOverlapException)
        0 * visitDao.insert(_)
    }

    // ---------- status transitions ----------

    def 'completing a SCHEDULED visit updates status and writes the outbox event in the same transaction'() {
        given:
        visitDao.findByIdForUpdate(123L) >> Optional.of(scheduledVisit(123L, 45L))
        OutboxEvent written = null

        when:
        def result = service.updateStatus(123L, VisitStatus.COMPLETED)

        then:
        1 * visitDao.updateStatus(123L, VisitStatus.COMPLETED, _ as Instant)
        1 * outboxEventDao.insert(_ as OutboxEvent) >> { OutboxEvent e -> written = e; e }
        result.status() == VisitStatus.COMPLETED

        and: 'outbox row targets the shared topology'
        written.exchange == VisitEventsTopology.EXCHANGE
        written.routingKey == VisitEventsTopology.ROUTING_KEY_VISIT_COMPLETED
        written.eventId != null

        and: 'payload matches CONTRACTS.md'
        def payload = new JsonSlurper().parseText(written.payload)
        payload.eventId == written.eventId.toString()
        payload.visitId == 123
        payload.patientId == 45
        payload.completedAt == '2026-09-01T10:30:00Z'
    }

    def 'cancelling a SCHEDULED visit does not publish any event'() {
        given:
        visitDao.findByIdForUpdate(123L) >> Optional.of(scheduledVisit(123L, 45L))

        when:
        def result = service.updateStatus(123L, VisitStatus.CANCELLED)

        then:
        1 * visitDao.updateStatus(123L, VisitStatus.CANCELLED, _ as Instant)
        0 * outboxEventDao._
        result.status() == VisitStatus.CANCELLED
    }

    def 'rejects forbidden transition #from -> #target with a conflict'() {
        given:
        visitDao.findByIdForUpdate(123L) >> Optional.of(visitWithStatus(123L, from))

        when:
        service.updateStatus(123L, target)

        then:
        thrown(IllegalStatusTransitionException)
        0 * visitDao.updateStatus(*_)
        0 * outboxEventDao._

        where:
        from                  | target
        VisitStatus.COMPLETED | VisitStatus.CANCELLED
        VisitStatus.COMPLETED | VisitStatus.SCHEDULED
        VisitStatus.CANCELLED | VisitStatus.COMPLETED
        VisitStatus.CANCELLED | VisitStatus.SCHEDULED
        VisitStatus.SCHEDULED | VisitStatus.SCHEDULED
    }

    def 'updating status of a missing visit fails with not found'() {
        given:
        visitDao.findByIdForUpdate(999L) >> Optional.empty()

        when:
        service.updateStatus(999L, VisitStatus.COMPLETED)

        then:
        thrown(VisitNotFoundException)
    }

    // ---------- reads ----------

    def 'returns a visit by id'() {
        given:
        visitDao.findById(123L) >> Optional.of(scheduledVisit(123L, 45L))

        expect:
        service.getVisit(123L).id() == 123L
    }

    def 'getting a missing visit fails with not found'() {
        given:
        visitDao.findById(999L) >> Optional.empty()

        when:
        service.getVisit(999L)

        then:
        thrown(VisitNotFoundException)
    }

    def 'list skips the page query when the count is zero'() {
        given:
        def query = new VisitListQuery(0, 20, 45L, VisitStatus.SCHEDULED, START, END)

        when:
        def page = service.listVisits(query)

        then:
        1 * visitDao.count(new VisitSearchCriteria(45L, VisitStatus.SCHEDULED, START, END)) >> 0L
        0 * visitDao.findPage(*_)
        page.items().isEmpty()
        page.totalElements() == 0
    }

    def 'list returns mapped items with paging metadata'() {
        given:
        def query = new VisitListQuery(1, 2, null, null, null, null)

        when:
        def page = service.listVisits(query)

        then:
        1 * visitDao.count(new VisitSearchCriteria(null, null, null, null)) >> 5L
        1 * visitDao.findPage(new VisitSearchCriteria(null, null, null, null), 1, 2) >>
                [scheduledVisit(3L, 45L), scheduledVisit(4L, 46L)]
        page.items()*.id() == [3L, 4L]
        page.page() == 1
        page.size() == 2
        page.totalElements() == 5
    }

    // ---------- fixtures ----------

    private static Visit scheduledVisit(Long id, Long patientId) {
        visitWithStatus(id, VisitStatus.SCHEDULED, patientId)
    }

    private static Visit visitWithStatus(Long id, VisitStatus status, Long patientId = 45L) {
        Visit.builder()
                .id(id).patientId(patientId).doctorName('Dr. House')
                .startTime(START).endTime(END)
                .status(status).reason('checkup')
                .createdAt(START).updatedAt(START)
                .build()
    }
}
