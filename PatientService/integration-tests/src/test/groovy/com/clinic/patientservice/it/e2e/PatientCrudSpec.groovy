package com.clinic.patientservice.it.e2e

import com.clinic.patientservice.controller.ApiPaths
import com.clinic.patientservice.it.BaseSpecification
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.http.HttpEntity
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus

class PatientCrudSpec extends BaseSpecification {

    @Autowired
    TestRestTemplate restTemplate

    def "full CRUD round trip"() {
        when: "create"
        def created = restTemplate.postForEntity(ApiPaths.PatientPaths.PATIENTS, body("Jane", "jane@example.com"), Map)

        then:
        created.statusCode == HttpStatus.CREATED
        created.body.id != null
        created.body.email == "jane@example.com"
        created.body.createdAt != null
        created.body.lastVisitDate == null

        when: "read"
        def id = (created.body.id as Long)
        def fetched = restTemplate.getForEntity("${ApiPaths.PatientPaths.PATIENTS}/${id}", Map)

        then:
        fetched.statusCode == HttpStatus.OK
        fetched.body.firstName == "Jane"

        when: "update"
        def updated = restTemplate.exchange("${ApiPaths.PatientPaths.PATIENTS}/${id}", HttpMethod.PUT,
                new HttpEntity(body("Janet", "janet@example.com")), Map)

        then:
        updated.statusCode == HttpStatus.OK
        updated.body.firstName == "Janet"
        updated.body.email == "janet@example.com"

        when: "delete"
        def deleted = restTemplate.exchange("${ApiPaths.PatientPaths.PATIENTS}/${id}", HttpMethod.DELETE, null, Map)

        then:
        deleted.statusCode == HttpStatus.NO_CONTENT
        databaseHelper.patientCount() == 0

        when: "read after delete"
        def gone = restTemplate.getForEntity("${ApiPaths.PatientPaths.PATIENTS}/${id}", Map)

        then:
        gone.statusCode == HttpStatus.NOT_FOUND
    }

    def "unknown patient returns 404 with the contract error body"() {
        when:
        def response = restTemplate.getForEntity("${ApiPaths.PatientPaths.PATIENTS}/424242", Map)

        then:
        response.statusCode == HttpStatus.NOT_FOUND
        with(response.body) {
            status == 404
            error == "Not Found"
            message == "Patient 424242 not found"
            path == "${ApiPaths.PatientPaths.PATIENTS}/424242"
            timestamp != null
        }
    }

    def "duplicate email returns 409 and stores nothing"() {
        given:
        databaseHelper.insertPatient("Jane", "Doe", "taken@example.com")

        when:
        def response = restTemplate.postForEntity(ApiPaths.PatientPaths.PATIENTS, body("John", "taken@example.com"), Map)

        then:
        response.statusCode == HttpStatus.CONFLICT
        response.body.error == "Conflict"
        databaseHelper.patientCount() == 1
    }

    def "validation failure returns 400 with fieldErrors"() {
        when:
        def response = restTemplate.postForEntity(ApiPaths.PatientPaths.PATIENTS,
                [firstName: "", lastName: "Doe", dateOfBirth: "1990-05-01", email: "not-an-email"], Map)

        then:
        response.statusCode == HttpStatus.BAD_REQUEST
        response.body.status == 400
        response.body.fieldErrors*.field.toSet() == ["firstName", "email"].toSet()
        databaseHelper.patientCount() == 0
    }

    def "list supports paging with total count and name and email filters"() {
        given:
        databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")
        databaseHelper.insertPatient("John", "Smith", "john@example.com")
        databaseHelper.insertPatient("Dorothy", "Miller", "dorothy@example.com")

        when:
        def all = restTemplate.getForEntity("${ApiPaths.PatientPaths.PATIENTS}?page=0&size=2", Map)

        then:
        all.body.totalElements == 3
        all.body.content.size() == 2
        all.body.page == 0
        all.body.size == 2

        when:
        def filtered = restTemplate.getForEntity("${ApiPaths.PatientPaths.PATIENTS}?name=do&email=jane@example.com", Map)

        then:
        filtered.body.totalElements == 1
        filtered.body.content*.email == ["jane@example.com"]
    }

    private static Map body(String firstName, String email) {
        [
                firstName  : firstName,
                lastName   : "Doe",
                dateOfBirth: "1990-05-01",
                email      : email,
                phone      : "+380501112233",
        ]
    }
}
