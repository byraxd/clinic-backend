package com.clinic.patientservice.it.dao

import com.clinic.patientservice.dao.PatientDao
import com.clinic.patientservice.entity.Patient
import com.clinic.patientservice.it.BaseSpecification
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DuplicateKeyException

import java.time.LocalDate

class PatientDaoSpec extends BaseSpecification {

    @Autowired
    PatientDao patientDao

    // --- create / find ---

    def "create fills id and db-managed timestamps"() {
        when:
        def created = patientDao.create(newPatient("Jane", "Doe", "jane@example.com"))

        then:
        created.id != null
        created.createdAt != null
        created.updatedAt != null
        created.lastVisitDate == null

        and:
        patientDao.findById(created.id).get().email == "jane@example.com"
    }

    def "create with a duplicate email violates uq_patient_email"() {
        given:
        patientDao.create(newPatient("Jane", "Doe", "same@example.com"))

        when:
        patientDao.create(newPatient("John", "Smith", "same@example.com"))

        then:
        thrown(DuplicateKeyException)
    }

    def "findById of an unknown id is empty"() {
        expect:
        patientDao.findById(424242L).isEmpty()
    }

    // --- shared WHERE builder: count and page can never disagree ---

    def "name filter is a case-insensitive substring over first and last name, count agrees with page"() {
        given:
        databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")
        databaseHelper.insertPatient("John", "Smith", "john@example.com")
        databaseHelper.insertPatient("Dorothy", "Miller", "dorothy@example.com")

        when: "substring 'do' matches last name Doe and first name Dorothy, any case"
        def page = patientDao.findPage("DO", null, 10, 0)

        then:
        page*.email.toSet() == ["jane@example.com", "dorothy@example.com"].toSet()
        patientDao.count("DO", null) == 2
    }

    def "email filter is an exact match"() {
        given:
        databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")
        databaseHelper.insertPatient("Janet", "Doe", "jane2@example.com")

        expect:
        patientDao.count(null, "jane@example.com") == 1
        patientDao.findPage(null, "jane@example.com", 10, 0)*.firstName == ["Jane"]
        patientDao.count(null, "jane") == 0
    }

    def "filters combine with AND"() {
        given:
        databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")
        databaseHelper.insertPatient("John", "Doe", "john@example.com")

        expect:
        patientDao.count("doe", "john@example.com") == 1
        patientDao.findPage("doe", "john@example.com", 10, 0)*.firstName == ["John"]
    }

    def "LIKE wildcards in the search value are escaped, not interpreted"() {
        given: "a patient whose name contains literal % and _"
        databaseHelper.insertPatient("100%_special", "Case", "special@example.com")
        databaseHelper.insertPatient("Plain", "Name", "plain@example.com")

        expect: "'%' matches only the literal-percent patient, not everyone"
        patientDao.findPage("%", null, 10, 0)*.email == ["special@example.com"]
        patientDao.count("%", null) == 1

        and: "'_' does not act as single-char wildcard"
        patientDao.findPage("_", null, 10, 0)*.email == ["special@example.com"]

        and: "backslash in the value does not break the query"
        patientDao.count("\\", null) == 0
    }

    def "pagination slices the id-ordered result and count stays the total"() {
        given:
        def ids = (1..5).collect { databaseHelper.insertPatient("P$it", "Person", "p$it@example.com") }

        when:
        def secondPage = patientDao.findPage(null, null, 2, 2)

        then:
        secondPage*.id == ids[2..3]
        patientDao.count(null, null) == 5
    }

    def "an offset beyond int range is accepted by the database and yields an empty page"() {
        given:
        databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")

        expect: "OFFSET 3000000000 is a valid bigint, not a wrapped negative"
        patientDao.findPage(null, null, 100, 3_000_000_000L).isEmpty()
    }

    // --- update / delete ---

    def "update rewrites the row and returns the fresh state"() {
        given:
        def id = databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")

        when:
        def updated = patientDao.update(new Patient(id, "Janet", "Doe", LocalDate.parse("1991-06-02"),
                "janet@example.com", "+380671112233", null, null, null))

        then:
        with(updated.get()) {
            firstName == "Janet"
            email == "janet@example.com"
            dateOfBirth == LocalDate.parse("1991-06-02")
        }
    }

    def "update of an unknown id returns empty"() {
        expect:
        patientDao.update(newPatient("Ghost", "Row", "ghost@example.com").tap { id = 424242L }).isEmpty()
    }

    def "delete reports whether a row was removed"() {
        given:
        def id = databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")

        expect:
        patientDao.delete(id)
        !patientDao.delete(id)
    }

    // --- last_visit_date ---

    def "updateLastVisitDate sets the date when it was null"() {
        given:
        def id = databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")

        expect:
        patientDao.updateLastVisitDate(id, LocalDate.parse("2026-08-01")) == 1
        databaseHelper.lastVisitDate(id) == LocalDate.parse("2026-08-01")
    }

    def "an out-of-order older event can never move last_visit_date backwards"() {
        given:
        def id = databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")
        databaseHelper.setLastVisitDateDirectly(id, LocalDate.parse("2026-08-15"))

        when: "an event for an earlier visit arrives late"
        patientDao.updateLastVisitDate(id, LocalDate.parse("2026-08-01"))

        then:
        databaseHelper.lastVisitDate(id) == LocalDate.parse("2026-08-15")
    }

    def "updateLastVisitDate of an unknown patient touches no rows"() {
        expect:
        patientDao.updateLastVisitDate(424242L, LocalDate.parse("2026-08-01")) == 0
    }

    private static Patient newPatient(String first, String last, String email) {
        new Patient(null, first, last, LocalDate.parse("1990-05-01"), email, "+380501112233", null, null, null)
    }
}
