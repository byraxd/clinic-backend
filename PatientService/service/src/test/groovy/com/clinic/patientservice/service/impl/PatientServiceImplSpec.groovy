package com.clinic.patientservice.service.impl

import com.clinic.patientservice.config.PatientCacheEvictor
import com.clinic.patientservice.dao.PatientDao
import com.clinic.patientservice.dao.ProcessedEventDao
import com.clinic.patientservice.entity.Patient
import com.clinic.patientservice.exception.EmailConflictException
import com.clinic.patientservice.exception.PatientNotFoundException
import com.clinic.patientservice.mapper.PatientMapperImpl
import com.clinic.patientservice.service.dto.PatientDto
import org.springframework.dao.DuplicateKeyException
import spock.lang.Specification

import java.time.Instant
import java.time.LocalDate

class PatientServiceImplSpec extends Specification {

    PatientDao patientDao = Mock()
    ProcessedEventDao processedEventDao = Mock()
    PatientCacheEvictor patientCacheEvictor = Mock()

    // real MapStruct-generated mapper: mapping is part of the behavior under test
    PatientServiceImpl service = new PatientServiceImpl(
            patientDao, processedEventDao, new PatientMapperImpl(), patientCacheEvictor)

    // --- create ---

    def "create stores the patient and returns the persisted state"() {
        given:
        patientDao.create(_ as Patient) >> { Patient p ->
            storedPatient(7L, p.firstName, p.lastName, p.email)
        }

        when:
        def result = service.create(requestDto("Jane", "Doe", "jane@example.com"))

        then:
        result.id() == 7L
        result.email() == "jane@example.com"
        result.createdAt() != null
    }

    def "create translates a unique-email violation into EmailConflictException"() {
        given:
        patientDao.create(_ as Patient) >> { throw new DuplicateKeyException("uq_patient_email") }

        when:
        service.create(requestDto("Jane", "Doe", "taken@example.com"))

        then:
        def ex = thrown(EmailConflictException)
        ex.message.contains("taken@example.com")
    }

    // --- getById ---

    def "getById returns the mapped patient"() {
        given:
        patientDao.findById(7L) >> Optional.of(storedPatient(7L, "Jane", "Doe", "jane@example.com"))

        expect:
        service.getById(7L).firstName() == "Jane"
    }

    def "getById throws PatientNotFoundException for an unknown id"() {
        given:
        patientDao.findById(99L) >> Optional.empty()

        when:
        service.getById(99L)

        then:
        def ex = thrown(PatientNotFoundException)
        ex.message == "Patient 99 not found"
    }

    // --- getPatients ---

    def "getPatients translates page and size into limit and offset"() {
        when:
        def page = service.getPatients(2, 10, "do", null)

        then:
        1 * patientDao.count("do", null) >> 21L
        1 * patientDao.findPage("do", null, 10, 20L) >> [storedPatient(7L, "Jane", "Doe", "jane@example.com")]
        page.totalElements() == 21L
        page.content()*.id() == [7L]
        page.page() == 2
        page.size() == 10
    }

    def "getPatients computes the offset in long arithmetic so a high page cannot overflow"() {
        when: "page * size exceeds Integer.MAX_VALUE"
        service.getPatients(page, size, null, null)

        then: "the offset stays positive and exact instead of wrapping"
        1 * patientDao.count(null, null) >> 1L
        1 * patientDao.findPage(null, null, size, expectedOffset) >> []

        where:
        page        | size || expectedOffset
        30_000_000  | 100  || 3_000_000_000L
        100_000_000 | 100  || 10_000_000_000L
        21_474_837  | 100  || 2_147_483_700L
    }

    def "getPatients skips the page query entirely when the count is zero"() {
        when:
        def page = service.getPatients(0, 20, null, "nobody@example.com")

        then:
        1 * patientDao.count(null, "nobody@example.com") >> 0L
        0 * patientDao.findPage(*_)
        page.content().isEmpty()
        page.totalElements() == 0L
    }

    // --- update ---

    def "update pushes the path id into the entity and returns the fresh row"() {
        given:
        Patient captured = null
        patientDao.update(_ as Patient) >> { Patient p ->
            captured = p
            Optional.of(storedPatient(7L, p.firstName, p.lastName, p.email))
        }

        when:
        def result = service.update(7L, requestDto("Janet", "Doe", "jane@example.com"))

        then:
        captured.id == 7L
        result.firstName() == "Janet"
    }

    def "update throws PatientNotFoundException when no row matched"() {
        given:
        patientDao.update(_ as Patient) >> Optional.empty()

        when:
        service.update(99L, requestDto("Jane", "Doe", "jane@example.com"))

        then:
        thrown(PatientNotFoundException)
    }

    def "update translates a unique-email violation into EmailConflictException"() {
        given:
        patientDao.update(_ as Patient) >> { throw new DuplicateKeyException("uq_patient_email") }

        when:
        service.update(7L, requestDto("Jane", "Doe", "taken@example.com"))

        then:
        thrown(EmailConflictException)
    }

    // --- delete ---

    def "delete throws PatientNotFoundException when nothing was deleted"() {
        given:
        patientDao.delete(99L) >> false

        when:
        service.delete(99L)

        then:
        thrown(PatientNotFoundException)
    }

    def "delete succeeds silently when a row was removed"() {
        given:
        patientDao.delete(7L) >> true

        when:
        service.delete(7L)

        then:
        noExceptionThrown()
    }

    // --- applyVisitCompleted ---

    def "first delivery of an event updates last_visit_date with the UTC date"() {
        given:
        def eventId = UUID.randomUUID()

        when:
        // 23:30Z stays 2026-08-06 in UTC even though it is already 07 Aug in e.g. Kyiv
        service.applyVisitCompleted(eventId, 45L, Instant.parse("2026-08-06T23:30:00Z"))

        then:
        1 * processedEventDao.markProcessed(eventId) >> true
        1 * patientDao.updateLastVisitDate(45L, LocalDate.parse("2026-08-06")) >> 1
        1 * patientCacheEvictor.evictAfterCommit(45L)
    }

    def "redelivered event does not evict the cache: nothing changed"() {
        given:
        def eventId = UUID.randomUUID()
        processedEventDao.markProcessed(eventId) >> false

        when:
        service.applyVisitCompleted(eventId, 45L, Instant.parse("2026-08-06T14:30:00Z"))

        then:
        0 * patientCacheEvictor.evictAfterCommit(_)
    }

    def "an event for an unknown patient does not evict the cache"() {
        given:
        processedEventDao.markProcessed(_ as UUID) >> true
        patientDao.updateLastVisitDate(99L, _ as LocalDate) >> 0

        when:
        service.applyVisitCompleted(UUID.randomUUID(), 99L, Instant.parse("2026-08-06T14:30:00Z"))

        then:
        thrown(PatientNotFoundException)
        0 * patientCacheEvictor.evictAfterCommit(_)
    }

    def "redelivered event is skipped without touching the patient"() {
        given:
        def eventId = UUID.randomUUID()
        processedEventDao.markProcessed(eventId) >> false

        when:
        service.applyVisitCompleted(eventId, 45L, Instant.parse("2026-08-06T14:30:00Z"))

        then:
        noExceptionThrown()
        0 * patientDao.updateLastVisitDate(*_)
    }

    def "event for an unknown patient fails so it can be dead-lettered"() {
        given:
        processedEventDao.markProcessed(_ as UUID) >> true
        patientDao.updateLastVisitDate(99L, _ as LocalDate) >> 0

        when:
        service.applyVisitCompleted(UUID.randomUUID(), 99L, Instant.parse("2026-08-06T14:30:00Z"))

        then:
        thrown(PatientNotFoundException)
    }

    // --- fixtures ---

    private static PatientDto requestDto(String first, String last, String email) {
        new PatientDto(null, first, last, LocalDate.parse("1990-05-01"), email, "+380501112233", null, null, null)
    }

    private static Patient storedPatient(Long id, String first, String last, String email) {
        new Patient(id, first, last, LocalDate.parse("1990-05-01"), email, "+380501112233",
                null, Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-01T00:00:00Z"))
    }
}
