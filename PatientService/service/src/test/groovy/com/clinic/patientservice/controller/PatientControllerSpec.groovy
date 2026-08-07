package com.clinic.patientservice.controller

import com.clinic.patientservice.exception.EmailConflictException
import com.clinic.patientservice.exception.PatientNotFoundException
import com.clinic.patientservice.mapper.PatientResponseMapperImpl
import com.clinic.patientservice.service.PatientService
import com.clinic.patientservice.service.dto.PatientDto
import com.clinic.patientservice.service.dto.PatientPage
import groovy.json.JsonOutput
import org.spockframework.spring.SpringBean
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import spock.lang.Specification

import java.time.Instant
import java.time.LocalDate

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@WebMvcTest(PatientController)
@Import(PatientResponseMapperImpl)
class PatientControllerSpec extends Specification {

    @Autowired
    MockMvc mockMvc

    @SpringBean
    PatientService patientService = Mock()

    // --- create ---

    def "POST with a valid body returns 201 and the created patient"() {
        given:
        patientService.create(_ as PatientDto) >> storedDto()

        expect:
        mockMvc.perform(post(ApiPaths.PatientPaths.PATIENTS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath('$.id').value(7))
                .andExpect(jsonPath('$.email').value("jane@example.com"))
                .andExpect(jsonPath('$.createdAt').exists())
    }

    def "POST with invalid fields returns 400 with the structured error body and fieldErrors"() {
        expect:
        mockMvc.perform(post(ApiPaths.PatientPaths.PATIENTS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(JsonOutput.toJson([firstName: "", lastName: "Doe", dateOfBirth: "2999-01-01", email: "not-an-email"])))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath('$.status').value(400))
                .andExpect(jsonPath('$.error').value("Bad Request"))
                .andExpect(jsonPath('$.path').value(ApiPaths.PatientPaths.PATIENTS))
                .andExpect(jsonPath('$.timestamp').exists())
                .andExpect(jsonPath('$.fieldErrors', org.hamcrest.Matchers.hasSize(3)))
    }

    def "POST with a duplicate email returns 409 with the structured error body"() {
        given:
        patientService.create(_ as PatientDto) >> { throw new EmailConflictException("jane@example.com") }

        expect:
        mockMvc.perform(post(ApiPaths.PatientPaths.PATIENTS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath('$.status').value(409))
                .andExpect(jsonPath('$.error').value("Conflict"))
                .andExpect(jsonPath('$.message').value("Email jane@example.com is already in use"))
    }

    // --- get by id ---

    def "GET by id returns the patient"() {
        given:
        patientService.getById(7L) >> storedDto()

        expect:
        mockMvc.perform(get(ApiPaths.PatientPaths.PATIENTS + "/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$.firstName').value("Jane"))
                .andExpect(jsonPath('$.lastVisitDate').value("2026-08-01"))
    }

    def "GET by unknown id returns 404 with the structured error body"() {
        given:
        patientService.getById(99L) >> { throw new PatientNotFoundException(99L) }

        expect:
        mockMvc.perform(get(ApiPaths.PatientPaths.PATIENTS + "/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath('$.status').value(404))
                .andExpect(jsonPath('$.error').value("Not Found"))
                .andExpect(jsonPath('$.message').value("Patient 99 not found"))
                .andExpect(jsonPath('$.path').value(ApiPaths.PatientPaths.PATIENTS + "/99"))
    }

    def "GET with a non-numeric id returns 400"() {
        expect:
        mockMvc.perform(get(ApiPaths.PatientPaths.PATIENTS + "/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath('$.status').value(400))
    }

    // --- list ---

    def "GET list without params uses page 0 and size 20"() {
        when:
        def result = mockMvc.perform(get(ApiPaths.PatientPaths.PATIENTS))

        then:
        1 * patientService.getPatients(0, 20, null, null) >> new PatientPage([storedDto()], 0, 20, 1L)
        result.andExpect(status().isOk())
                .andExpect(jsonPath('$.content', org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath('$.totalElements').value(1))
                .andExpect(jsonPath('$.page').value(0))
                .andExpect(jsonPath('$.size').value(20))
    }

    def "GET list forwards paging and filter params"() {
        when:
        def result = mockMvc.perform(get(ApiPaths.PatientPaths.PATIENTS + "?page=2&size=50&name=doe&email=jane@example.com"))

        then:
        1 * patientService.getPatients(2, 50, "doe", "jane@example.com") >> new PatientPage([], 2, 50, 0L)
        result.andExpect(status().isOk())
    }

    def "GET list with an out-of-range size returns 400"() {
        expect:
        mockMvc.perform(get(ApiPaths.PatientPaths.PATIENTS + "?size=1000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath('$.fieldErrors').exists())
    }

    // --- update / delete ---

    def "PUT returns the updated patient"() {
        given:
        patientService.update(7L, _ as PatientDto) >> storedDto()

        expect:
        mockMvc.perform(put(ApiPaths.PatientPaths.PATIENTS + "/7")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$.id').value(7))
    }

    def "DELETE returns 204 and delegates to the service"() {
        when:
        def result = mockMvc.perform(delete(ApiPaths.PatientPaths.PATIENTS + "/7"))

        then:
        1 * patientService.delete(7L)
        result.andExpect(status().isNoContent())
    }

    // --- fixtures ---

    private static String validBody() {
        JsonOutput.toJson([
                firstName  : "Jane",
                lastName   : "Doe",
                dateOfBirth: "1990-05-01",
                email      : "jane@example.com",
                phone      : "+380501112233",
        ])
    }

    private static PatientDto storedDto() {
        new PatientDto(7L, "Jane", "Doe", LocalDate.parse("1990-05-01"), "jane@example.com",
                "+380501112233", LocalDate.parse("2026-08-01"),
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-01T00:00:00Z"))
    }
}
