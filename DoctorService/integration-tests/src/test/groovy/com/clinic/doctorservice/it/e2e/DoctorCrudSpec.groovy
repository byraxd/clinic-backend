package com.clinic.doctorservice.it.e2e

import com.clinic.doctorservice.controller.ApiPaths
import com.clinic.doctorservice.it.BaseSpecification
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.http.HttpEntity
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus

class DoctorCrudSpec extends BaseSpecification {

    @Autowired
    TestRestTemplate restTemplate

    def "full CRUD round trip"() {
        when: "create"
        def created = restTemplate.postForEntity(ApiPaths.DoctorPaths.DOCTORS, body("Jane", "jane@example.com"), Map)

        then:
        created.statusCode == HttpStatus.CREATED
        created.body.id != null
        created.body.email == "jane@example.com"
        created.body.createdAt != null

        when: "read"
        def id = (created.body.id as Long)
        def fetched = restTemplate.getForEntity("${ApiPaths.DoctorPaths.DOCTORS}/${id}", Map)

        then:
        fetched.statusCode == HttpStatus.OK
        fetched.body.firstName == "Jane"

        when: "update"
        def updated = restTemplate.exchange("${ApiPaths.DoctorPaths.DOCTORS}/${id}", HttpMethod.PUT,
                new HttpEntity(body("Janet", "janet@example.com")), Map)

        then:
        updated.statusCode == HttpStatus.OK
        updated.body.firstName == "Janet"
        updated.body.email == "janet@example.com"

        when: "delete"
        def deleted = restTemplate.exchange("${ApiPaths.DoctorPaths.DOCTORS}/${id}", HttpMethod.DELETE, null, Map)

        then:
        deleted.statusCode == HttpStatus.NO_CONTENT
        databaseHelper.doctorCount() == 0

        when: "read after delete"
        def gone = restTemplate.getForEntity("${ApiPaths.DoctorPaths.DOCTORS}/${id}", Map)

        then:
        gone.statusCode == HttpStatus.NOT_FOUND
    }

    def "unknown doctor returns 404 with the contract error body"() {
        when:
        def response = restTemplate.getForEntity("${ApiPaths.DoctorPaths.DOCTORS}/424242", Map)

        then:
        response.statusCode == HttpStatus.NOT_FOUND
        with(response.body) {
            status == 404
            error == "Not Found"
            message == "Doctor 424242 not found"
            path == "${ApiPaths.DoctorPaths.DOCTORS}/424242"
            timestamp != null
        }
    }

    def "duplicate email returns 409 and stores nothing"() {
        given:
        databaseHelper.insertDoctor("Jane", "Doe", "taken@example.com")

        when:
        def response = restTemplate.postForEntity(ApiPaths.DoctorPaths.DOCTORS, body("John", "taken@example.com"), Map)

        then:
        response.statusCode == HttpStatus.CONFLICT
        response.body.error == "Conflict"
        databaseHelper.doctorCount() == 1
    }

    def "validation failure returns 400 with fieldErrors"() {
        when:
        def response = restTemplate.postForEntity(ApiPaths.DoctorPaths.DOCTORS,
                [firstName: "", lastName: "Doe", specialization: "Cardiology", email: "not-an-email"], Map)

        then:
        response.statusCode == HttpStatus.BAD_REQUEST
        response.body.status == 400
        response.body.fieldErrors*.field.toSet() == ["firstName", "email"].toSet()
        databaseHelper.doctorCount() == 0
    }

    def "list supports paging with total count and name and specialization filters"() {
        given:
        databaseHelper.insertDoctor("Jane", "Doe", "jane@example.com", "Cardiology")
        databaseHelper.insertDoctor("John", "Smith", "john@example.com", "Neurology")
        databaseHelper.insertDoctor("Dorothy", "Miller", "dorothy@example.com", "Neurology")

        when:
        def all = restTemplate.getForEntity("${ApiPaths.DoctorPaths.DOCTORS}?page=0&size=2", Map)

        then:
        all.body.totalElements == 3
        all.body.content.size() == 2
        all.body.page == 0
        all.body.size == 2

        when:
        def filtered = restTemplate.getForEntity("${ApiPaths.DoctorPaths.DOCTORS}?name=do&specialization=Cardiology", Map)

        then:
        filtered.body.totalElements == 1
        filtered.body.content*.email == ["jane@example.com"]
    }

    private static Map body(String firstName, String email) {
        [
                firstName     : firstName,
                lastName      : "Doe",
                specialization: "Cardiology",
                email         : email,
                phone         : "+380501112233",
        ]
    }
}
