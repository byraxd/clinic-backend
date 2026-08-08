package com.clinic.patientservice.it.service

import com.clinic.patientservice.config.CacheConfig
import com.clinic.patientservice.exception.EmailConflictException
import com.clinic.patientservice.exception.PatientNotFoundException
import com.clinic.patientservice.it.BaseSpecification
import com.clinic.patientservice.service.PatientService
import com.clinic.patientservice.service.dto.PatientDto
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

import java.time.Instant
import java.time.LocalDate

/**
 * Service-layer integration spec: drives the {@link PatientService} interface
 * directly against the real database, below the HTTP layer.
 */
class PatientServiceSpec extends BaseSpecification {

    @Autowired
    PatientService patientService

    @Autowired
    PlatformTransactionManager transactionManager

    def "create persists the patient and returns db-managed fields"() {
        when:
        def created = patientService.create(dto("Jane", "jane@example.com"))

        then:
        created.id() != null
        created.createdAt() != null
        created.lastVisitDate() == null
        databaseHelper.patientCount() == 1
    }

    def "create with a taken email throws EmailConflictException and stores nothing extra"() {
        given:
        patientService.create(dto("Jane", "jane@example.com"))

        when:
        patientService.create(dto("Janet", "jane@example.com"))

        then:
        thrown(EmailConflictException)
        databaseHelper.patientCount() == 1
    }

    def "getById of a missing patient throws PatientNotFoundException"() {
        when:
        patientService.getById(424242L)

        then:
        thrown(PatientNotFoundException)
    }

    def "update rewrites the patient and returns the fresh state"() {
        given:
        def id = patientService.create(dto("Jane", "jane@example.com")).id()

        when:
        def updated = patientService.update(id, dto("Janet", "janet@example.com"))

        then:
        updated.firstName() == "Janet"
        updated.email() == "janet@example.com"
        databaseHelper.firstName(id) == "Janet"
    }

    def "delete of a missing patient throws PatientNotFoundException"() {
        when:
        patientService.delete(424242L)

        then:
        thrown(PatientNotFoundException)
    }

    def "getPatients combines paging with the name filter and a correct total"() {
        given:
        patientService.create(dto("Anna", "anna@example.com"))
        patientService.create(dto("Annabel", "annabel@example.com"))
        patientService.create(dto("Bob", "bob@example.com"))

        when:
        def pageOfAnnas = patientService.getPatients(0, 1, "ann", null)

        then:
        pageOfAnnas.totalElements() == 2
        pageOfAnnas.content().size() == 1
    }

    def "applyVisitCompleted updates last_visit_date exactly once per eventId"() {
        given:
        def id = patientService.create(dto("Jane", "jane@example.com")).id()
        def eventId = UUID.randomUUID()

        when: "the same event is applied twice, the second time with a later instant"
        patientService.applyVisitCompleted(eventId, id, Instant.parse("2026-05-10T09:00:00Z"))
        patientService.applyVisitCompleted(eventId, id, Instant.parse("2026-07-01T09:00:00Z"))

        then: "only the first application took effect"
        databaseHelper.lastVisitDate(id) == LocalDate.parse("2026-05-10")
        databaseHelper.processedEventCount() == 1
    }

    def "applyVisitCompleted for an unknown patient throws PatientNotFoundException"() {
        when:
        patientService.applyVisitCompleted(UUID.randomUUID(), 424242L, Instant.parse("2026-05-10T09:00:00Z"))

        then:
        thrown(PatientNotFoundException)
    }

    def "applyVisitCompleted holds the cache entry until its transaction commits"() {
        given: "a patient whose cache entry is warm"
        def id = patientService.create(dto("Jane", "jane@example.com")).id()
        patientService.getById(id)
        def cache = cacheManager.getCache(CacheConfig.PATIENTS_CACHE)
        assert cache.get(id) != null

        when: "the event is applied inside a transaction the test controls"
        def cachedInsideTransaction = new TransactionTemplate(transactionManager).execute {
            patientService.applyVisitCompleted(UUID.randomUUID(), id, Instant.parse("2026-05-10T09:00:00Z"))
            cache.get(id)
        }

        then: "the entry survived the open transaction — a concurrent read there would have"
        // re-cached the pre-commit row for the whole TTL — and is gone once it committed
        cachedInsideTransaction != null
        cache.get(id) == null

        and: "the next read reflects the committed update"
        patientService.getById(id).lastVisitDate() == LocalDate.parse("2026-05-10")
    }

    def "a rolled back applyVisitCompleted leaves the cache entry intact"() {
        given:
        def id = patientService.create(dto("Jane", "jane@example.com")).id()
        patientService.getById(id)
        def cache = cacheManager.getCache(CacheConfig.PATIENTS_CACHE)

        when:
        new TransactionTemplate(transactionManager).execute { status ->
            patientService.applyVisitCompleted(UUID.randomUUID(), id, Instant.parse("2026-05-10T09:00:00Z"))
            status.setRollbackOnly()
            null
        }

        then: "nothing was written, so the cached copy is still the truth"
        cache.get(id) != null
        databaseHelper.lastVisitDate(id) == null
        databaseHelper.processedEventCount() == 0
    }

    private static PatientDto dto(String firstName, String email) {
        new PatientDto(null, firstName, "Doe", LocalDate.parse("1990-05-01"), email, "+380501112233", null, null, null)
    }
}
