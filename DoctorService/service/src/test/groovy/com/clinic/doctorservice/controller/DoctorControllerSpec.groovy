package com.clinic.doctorservice.controller

import com.clinic.doctorservice.exception.DoctorNotFoundException
import com.clinic.doctorservice.exception.EmailConflictException
import com.clinic.doctorservice.mapper.DoctorResponseMapperImpl
import com.clinic.doctorservice.service.DoctorService
import com.clinic.doctorservice.service.dto.DoctorDto
import com.clinic.doctorservice.service.dto.DoctorPage
import groovy.json.JsonOutput
import org.spockframework.spring.SpringBean
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import spock.lang.Specification

import java.time.Instant

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@WebMvcTest(DoctorController)
@Import(DoctorResponseMapperImpl)
class DoctorControllerSpec extends Specification {

    @Autowired
    MockMvc mockMvc

    @SpringBean
    DoctorService doctorService = Mock()

    // --- create ---

    def "POST with a valid body returns 201 and the created doctor"() {
        given:
        doctorService.create(_ as DoctorDto) >> storedDto()

        expect:
        mockMvc.perform(post(ApiPaths.DoctorPaths.DOCTORS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath('$.id').value(7))
                .andExpect(jsonPath('$.email').value("jane@example.com"))
                .andExpect(jsonPath('$.createdAt').exists())
    }

    def "POST with invalid fields returns 400 with the structured error body and fieldErrors"() {
        expect:
        mockMvc.perform(post(ApiPaths.DoctorPaths.DOCTORS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(JsonOutput.toJson([firstName: "", lastName: "Doe", email: "not-an-email"])))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath('$.status').value(400))
                .andExpect(jsonPath('$.error').value("Bad Request"))
                .andExpect(jsonPath('$.path').value(ApiPaths.DoctorPaths.DOCTORS))
                .andExpect(jsonPath('$.timestamp').exists())
                .andExpect(jsonPath('$.fieldErrors', org.hamcrest.Matchers.hasSize(3)))
    }

    def "POST with a duplicate email returns 409 with the structured error body"() {
        given:
        doctorService.create(_ as DoctorDto) >> { throw new EmailConflictException("jane@example.com") }

        expect:
        mockMvc.perform(post(ApiPaths.DoctorPaths.DOCTORS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath('$.status').value(409))
                .andExpect(jsonPath('$.error').value("Conflict"))
                .andExpect(jsonPath('$.message').value("Email jane@example.com is already in use"))
    }

    // --- get by id ---

    def "GET by id returns the doctor"() {
        given:
        doctorService.getById(7L) >> storedDto()

        expect:
        mockMvc.perform(get(ApiPaths.DoctorPaths.DOCTORS + "/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$.firstName').value("Jane"))
                .andExpect(jsonPath('$.specialization').value("Cardiology"))
    }

    def "GET by unknown id returns 404 with the structured error body"() {
        given:
        doctorService.getById(99L) >> { throw new DoctorNotFoundException(99L) }

        expect:
        mockMvc.perform(get(ApiPaths.DoctorPaths.DOCTORS + "/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath('$.status').value(404))
                .andExpect(jsonPath('$.error').value("Not Found"))
                .andExpect(jsonPath('$.message').value("Doctor 99 not found"))
                .andExpect(jsonPath('$.path').value(ApiPaths.DoctorPaths.DOCTORS + "/99"))
    }

    def "GET with a non-numeric id returns 400"() {
        expect:
        mockMvc.perform(get(ApiPaths.DoctorPaths.DOCTORS + "/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath('$.status').value(400))
    }

    // --- list ---

    def "GET list without params uses page 0 and size 20"() {
        when:
        def result = mockMvc.perform(get(ApiPaths.DoctorPaths.DOCTORS))

        then:
        1 * doctorService.getDoctors(0, 20, null, null) >> new DoctorPage([storedDto()], 0, 20, 1L)
        result.andExpect(status().isOk())
                .andExpect(jsonPath('$.content', org.hamcrest.Matchers.hasSize(1)))
                .andExpect(jsonPath('$.totalElements').value(1))
                .andExpect(jsonPath('$.page').value(0))
                .andExpect(jsonPath('$.size').value(20))
    }

    def "GET list forwards paging and filter params"() {
        when:
        def result = mockMvc.perform(get(ApiPaths.DoctorPaths.DOCTORS + "?page=2&size=50&name=doe&specialization=Cardiology"))

        then:
        1 * doctorService.getDoctors(2, 50, "doe", "Cardiology") >> new DoctorPage([], 2, 50, 0L)
        result.andExpect(status().isOk())
    }

    def "GET list with an out-of-range size returns 400"() {
        expect:
        mockMvc.perform(get(ApiPaths.DoctorPaths.DOCTORS + "?size=1000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath('$.fieldErrors').exists())
    }

    // --- update / delete ---

    def "PUT returns the updated doctor"() {
        given:
        doctorService.update(7L, _ as DoctorDto) >> storedDto()

        expect:
        mockMvc.perform(put(ApiPaths.DoctorPaths.DOCTORS + "/7")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validBody()))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$.id').value(7))
    }

    def "DELETE returns 204 and delegates to the service"() {
        when:
        def result = mockMvc.perform(delete(ApiPaths.DoctorPaths.DOCTORS + "/7"))

        then:
        1 * doctorService.delete(7L)
        result.andExpect(status().isNoContent())
    }

    // --- fixtures ---

    private static String validBody() {
        JsonOutput.toJson([
                firstName     : "Jane",
                lastName      : "Doe",
                specialization: "Cardiology",
                email         : "jane@example.com",
                phone         : "+380501112233",
        ])
    }

    private static DoctorDto storedDto() {
        new DoctorDto(7L, "Jane", "Doe", "Cardiology", "jane@example.com",
                "+380501112233",
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-01T00:00:00Z"))
    }
}
