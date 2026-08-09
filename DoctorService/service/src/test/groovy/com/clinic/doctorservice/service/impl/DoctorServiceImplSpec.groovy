package com.clinic.doctorservice.service.impl

import com.clinic.doctorservice.dao.DoctorDao
import com.clinic.doctorservice.entity.Doctor
import com.clinic.doctorservice.exception.DoctorNotFoundException
import com.clinic.doctorservice.exception.EmailConflictException
import com.clinic.doctorservice.mapper.DoctorMapperImpl
import com.clinic.doctorservice.service.dto.DoctorDto
import org.springframework.dao.DuplicateKeyException
import spock.lang.Specification

import java.time.Instant

class DoctorServiceImplSpec extends Specification {

    DoctorDao doctorDao = Mock()

    // real MapStruct-generated mapper: mapping is part of the behavior under test
    DoctorServiceImpl service = new DoctorServiceImpl(doctorDao, new DoctorMapperImpl())

    // --- create ---

    def "create stores the doctor and returns the persisted state"() {
        given:
        doctorDao.create(_ as Doctor) >> { Doctor d ->
            storedDoctor(7L, d.firstName, d.lastName, d.email)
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
        doctorDao.create(_ as Doctor) >> { throw new DuplicateKeyException("uq_doctor_email") }

        when:
        service.create(requestDto("Jane", "Doe", "taken@example.com"))

        then:
        def ex = thrown(EmailConflictException)
        ex.message.contains("taken@example.com")
    }

    // --- getById ---

    def "getById returns the mapped doctor"() {
        given:
        doctorDao.findById(7L) >> Optional.of(storedDoctor(7L, "Jane", "Doe", "jane@example.com"))

        expect:
        service.getById(7L).firstName() == "Jane"
    }

    def "getById throws DoctorNotFoundException for an unknown id"() {
        given:
        doctorDao.findById(99L) >> Optional.empty()

        when:
        service.getById(99L)

        then:
        def ex = thrown(DoctorNotFoundException)
        ex.message == "Doctor 99 not found"
    }

    // --- getDoctors ---

    def "getDoctors translates page and size into limit and offset"() {
        when:
        def page = service.getDoctors(2, 10, "do", null)

        then:
        1 * doctorDao.count("do", null) >> 21L
        1 * doctorDao.findPage("do", null, 10, 20L) >> [storedDoctor(7L, "Jane", "Doe", "jane@example.com")]
        page.totalElements() == 21L
        page.content()*.id() == [7L]
        page.page() == 2
        page.size() == 10
    }

    def "getDoctors computes the offset in long arithmetic so a high page cannot overflow"() {
        when: "page * size exceeds Integer.MAX_VALUE"
        service.getDoctors(page, size, null, null)

        then: "the offset stays positive and exact instead of wrapping"
        1 * doctorDao.count(null, null) >> 1L
        1 * doctorDao.findPage(null, null, size, expectedOffset) >> []

        where:
        page        | size || expectedOffset
        30_000_000  | 100  || 3_000_000_000L
        100_000_000 | 100  || 10_000_000_000L
        21_474_837  | 100  || 2_147_483_700L
    }

    def "getDoctors skips the page query entirely when the count is zero"() {
        when:
        def page = service.getDoctors(0, 20, null, "Nobodylogy")

        then:
        1 * doctorDao.count(null, "Nobodylogy") >> 0L
        0 * doctorDao.findPage(*_)
        page.content().isEmpty()
        page.totalElements() == 0L
    }

    // --- update ---

    def "update pushes the path id into the entity and returns the fresh row"() {
        given:
        Doctor captured = null
        doctorDao.update(_ as Doctor) >> { Doctor d ->
            captured = d
            Optional.of(storedDoctor(7L, d.firstName, d.lastName, d.email))
        }

        when:
        def result = service.update(7L, requestDto("Janet", "Doe", "jane@example.com"))

        then:
        captured.id == 7L
        result.firstName() == "Janet"
    }

    def "update throws DoctorNotFoundException when no row matched"() {
        given:
        doctorDao.update(_ as Doctor) >> Optional.empty()

        when:
        service.update(99L, requestDto("Jane", "Doe", "jane@example.com"))

        then:
        thrown(DoctorNotFoundException)
    }

    def "update translates a unique-email violation into EmailConflictException"() {
        given:
        doctorDao.update(_ as Doctor) >> { throw new DuplicateKeyException("uq_doctor_email") }

        when:
        service.update(7L, requestDto("Jane", "Doe", "taken@example.com"))

        then:
        thrown(EmailConflictException)
    }

    // --- delete ---

    def "delete throws DoctorNotFoundException when nothing was deleted"() {
        given:
        doctorDao.delete(99L) >> false

        when:
        service.delete(99L)

        then:
        thrown(DoctorNotFoundException)
    }

    def "delete succeeds silently when a row was removed"() {
        given:
        doctorDao.delete(7L) >> true

        when:
        service.delete(7L)

        then:
        noExceptionThrown()
    }

    // --- fixtures ---

    private static DoctorDto requestDto(String first, String last, String email) {
        new DoctorDto(null, first, last, "Cardiology", email, "+380501112233", null, null)
    }

    private static Doctor storedDoctor(Long id, String first, String last, String email) {
        new Doctor(id, first, last, "Cardiology", email, "+380501112233",
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-01T00:00:00Z"))
    }
}
