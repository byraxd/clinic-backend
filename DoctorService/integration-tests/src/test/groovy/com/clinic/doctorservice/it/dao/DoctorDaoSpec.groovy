package com.clinic.doctorservice.it.dao

import com.clinic.doctorservice.dao.DoctorDao
import com.clinic.doctorservice.entity.Doctor
import com.clinic.doctorservice.it.BaseSpecification
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DuplicateKeyException

class DoctorDaoSpec extends BaseSpecification {

    @Autowired
    DoctorDao doctorDao

    // --- create / find ---

    def "create fills id and db-managed timestamps"() {
        when:
        def created = doctorDao.create(newDoctor("Jane", "Doe", "jane@example.com"))

        then:
        created.id != null
        created.createdAt != null
        created.updatedAt != null

        and:
        doctorDao.findById(created.id).get().email == "jane@example.com"
    }

    def "create with a duplicate email violates uq_doctor_email"() {
        given:
        doctorDao.create(newDoctor("Jane", "Doe", "same@example.com"))

        when:
        doctorDao.create(newDoctor("John", "Smith", "same@example.com"))

        then:
        thrown(DuplicateKeyException)
    }

    def "findById of an unknown id is empty"() {
        expect:
        doctorDao.findById(424242L).isEmpty()
    }

    // --- shared WHERE builder: count and page can never disagree ---

    def "name filter is a case-insensitive substring over first and last name, count agrees with page"() {
        given:
        databaseHelper.insertDoctor("Jane", "Doe", "jane@example.com")
        databaseHelper.insertDoctor("John", "Smith", "john@example.com")
        databaseHelper.insertDoctor("Dorothy", "Miller", "dorothy@example.com")

        when: "substring 'do' matches last name Doe and first name Dorothy, any case"
        def page = doctorDao.findPage("DO", null, 10, 0)

        then:
        page*.email.toSet() == ["jane@example.com", "dorothy@example.com"].toSet()
        doctorDao.count("DO", null) == 2
    }

    def "specialization filter is an exact match"() {
        given:
        databaseHelper.insertDoctor("Jane", "Doe", "jane@example.com", "Cardiology")
        databaseHelper.insertDoctor("John", "Smith", "john@example.com", "Neurology")

        expect:
        doctorDao.count(null, "Cardiology") == 1
        doctorDao.findPage(null, "Cardiology", 10, 0)*.firstName == ["Jane"]
        doctorDao.count(null, "Cardio") == 0
    }

    def "filters combine with AND"() {
        given:
        databaseHelper.insertDoctor("Jane", "Doe", "jane@example.com", "Cardiology")
        databaseHelper.insertDoctor("John", "Doe", "john@example.com", "Neurology")

        expect:
        doctorDao.count("doe", "Neurology") == 1
        doctorDao.findPage("doe", "Neurology", 10, 0)*.firstName == ["John"]
    }

    def "LIKE wildcards in the search value are escaped, not interpreted"() {
        given: "a doctor whose name contains literal % and _"
        databaseHelper.insertDoctor("100%_special", "Case", "special@example.com")
        databaseHelper.insertDoctor("Plain", "Name", "plain@example.com")

        expect: "'%' matches only the literal-percent doctor, not everyone"
        doctorDao.findPage("%", null, 10, 0)*.email == ["special@example.com"]
        doctorDao.count("%", null) == 1

        and: "'_' does not act as single-char wildcard"
        doctorDao.findPage("_", null, 10, 0)*.email == ["special@example.com"]

        and: "backslash in the value does not break the query"
        doctorDao.count("\\", null) == 0
    }

    def "pagination slices the id-ordered result and count stays the total"() {
        given:
        def ids = (1..5).collect { databaseHelper.insertDoctor("D$it", "Person", "d$it@example.com") }

        when:
        def secondPage = doctorDao.findPage(null, null, 2, 2)

        then:
        secondPage*.id == ids[2..3]
        doctorDao.count(null, null) == 5
    }

    def "an offset beyond int range is accepted by the database and yields an empty page"() {
        given:
        databaseHelper.insertDoctor("Jane", "Doe", "jane@example.com")

        expect: "OFFSET 3000000000 is a valid bigint, not a wrapped negative"
        doctorDao.findPage(null, null, 100, 3_000_000_000L).isEmpty()
    }

    // --- update / delete ---

    def "update rewrites the row and returns the fresh state"() {
        given:
        def id = databaseHelper.insertDoctor("Jane", "Doe", "jane@example.com")

        when:
        def updated = doctorDao.update(new Doctor(id, "Janet", "Doe", "Neurology",
                "janet@example.com", "+380671112233", null, null))

        then:
        with(updated.get()) {
            firstName == "Janet"
            email == "janet@example.com"
            specialization == "Neurology"
        }
    }

    def "update of an unknown id returns empty"() {
        expect:
        doctorDao.update(newDoctor("Ghost", "Row", "ghost@example.com").tap { id = 424242L }).isEmpty()
    }

    def "delete reports whether a row was removed"() {
        given:
        def id = databaseHelper.insertDoctor("Jane", "Doe", "jane@example.com")

        expect:
        doctorDao.delete(id)
        !doctorDao.delete(id)
    }

    private static Doctor newDoctor(String first, String last, String email) {
        new Doctor(null, first, last, "Cardiology", email, "+380501112233", null, null)
    }
}
