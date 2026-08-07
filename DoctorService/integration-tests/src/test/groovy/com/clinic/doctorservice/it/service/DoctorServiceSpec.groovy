package com.clinic.doctorservice.it.service

import com.clinic.doctorservice.exception.DoctorNotFoundException
import com.clinic.doctorservice.exception.EmailConflictException
import com.clinic.doctorservice.it.BaseSpecification
import com.clinic.doctorservice.service.DoctorService
import com.clinic.doctorservice.service.dto.DoctorDto
import org.springframework.beans.factory.annotation.Autowired

/**
 * Service-layer integration spec: drives the {@link DoctorService} interface
 * directly against the real database, below the HTTP layer.
 */
class DoctorServiceSpec extends BaseSpecification {

    @Autowired
    DoctorService doctorService

    def "create persists the doctor and returns db-managed fields"() {
        when:
        def created = doctorService.create(dto("Jane", "jane@example.com"))

        then:
        created.id() != null
        created.createdAt() != null
        databaseHelper.doctorCount() == 1
    }

    def "create with a taken email throws EmailConflictException and stores nothing extra"() {
        given:
        doctorService.create(dto("Jane", "jane@example.com"))

        when:
        doctorService.create(dto("Janet", "jane@example.com"))

        then:
        thrown(EmailConflictException)
        databaseHelper.doctorCount() == 1
    }

    def "getById of a missing doctor throws DoctorNotFoundException"() {
        when:
        doctorService.getById(424242L)

        then:
        thrown(DoctorNotFoundException)
    }

    def "update rewrites the doctor and returns the fresh state"() {
        given:
        def id = doctorService.create(dto("Jane", "jane@example.com")).id()

        when:
        def updated = doctorService.update(id, dto("Janet", "janet@example.com"))

        then:
        updated.firstName() == "Janet"
        updated.email() == "janet@example.com"
        databaseHelper.firstName(id) == "Janet"
    }

    def "delete of a missing doctor throws DoctorNotFoundException"() {
        when:
        doctorService.delete(424242L)

        then:
        thrown(DoctorNotFoundException)
    }

    def "getDoctors combines paging with the name filter and a correct total"() {
        given:
        doctorService.create(dto("Anna", "anna@example.com"))
        doctorService.create(dto("Annabel", "annabel@example.com"))
        doctorService.create(dto("Bob", "bob@example.com"))

        when:
        def pageOfAnnas = doctorService.getDoctors(0, 1, "ann", null)

        then:
        pageOfAnnas.totalElements() == 2
        pageOfAnnas.content().size() == 1
    }

    private static DoctorDto dto(String firstName, String email) {
        new DoctorDto(null, firstName, "Doe", "Cardiology", email, "+380501112233", null, null)
    }
}
