package com.clinic.visittracker.controller

import com.clinic.visittracker.entity.VisitStatus
import com.clinic.visittracker.exception.IllegalStatusTransitionException
import com.clinic.visittracker.exception.PatientNotFoundException
import com.clinic.visittracker.exception.PatientServiceUnavailableException
import com.clinic.visittracker.exception.VisitNotFoundException
import com.clinic.visittracker.exception.VisitOverlapException
import com.clinic.visittracker.mapper.VisitResponseMapperImpl
import com.clinic.visittracker.service.VisitService
import com.clinic.visittracker.service.dto.CreateVisitCommand
import com.clinic.visittracker.service.dto.VisitDto
import com.clinic.visittracker.service.dto.VisitListQuery
import com.clinic.visittracker.service.dto.VisitPageDto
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@WebMvcTest(VisitController)
@Import(VisitResponseMapperImpl)
class VisitControllerSpec extends Specification {

    @Autowired
    MockMvc mockMvc

    @SpringBean
    VisitService visitService = Mock()

    static final Instant START = Instant.parse('2026-09-01T10:00:00Z')
    static final Instant END = Instant.parse('2026-09-01T10:30:00Z')

    // ---------- POST /api/v1/visits ----------

    def 'creating a visit returns 201 with the mapped body and UTC timestamps'() {
        given:
        visitService.createVisit(new CreateVisitCommand(45L, 'Dr. House', START, END, 'checkup')) >> visitDto()

        expect:
        mockMvc.perform(post(ApiPaths.VisitPaths.VISITS)
                .contentType(MediaType.APPLICATION_JSON)
                .content('''{"patientId":45,"doctorName":"Dr. House",
                             "startTime":"2026-09-01T12:00:00+02:00",
                             "endTime":"2026-09-01T12:30:00+02:00","reason":"checkup"}'''))
                .andExpect(status().isCreated())
                .andExpect(jsonPath('$.id').value(123))
                .andExpect(jsonPath('$.patientId').value(45))
                .andExpect(jsonPath('$.status').value('SCHEDULED'))
                .andExpect(jsonPath('$.startTime').value('2026-09-01T10:00:00Z'))
                .andExpect(jsonPath('$.endTime').value('2026-09-01T10:30:00Z'))
    }

    def 'invalid create payload returns 400 with structured fieldErrors'() {
        when:
        def result = mockMvc.perform(post(ApiPaths.VisitPaths.VISITS)
                .contentType(MediaType.APPLICATION_JSON)
                .content('{"patientId":null,"doctorName":"  ","startTime":null,"endTime":null}'))

        then:
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath('$.status').value(400))
                .andExpect(jsonPath('$.error').value('Bad Request'))
                .andExpect(jsonPath('$.path').value(ApiPaths.VisitPaths.VISITS))
                .andExpect(jsonPath('$.timestamp').exists())
                .andExpect(jsonPath('$.fieldErrors.length()').value(4))
                .andExpect(jsonPath("\$.fieldErrors[?(@.field=='patientId')]").exists())
                .andExpect(jsonPath("\$.fieldErrors[?(@.field=='doctorName')]").exists())

        and:
        0 * visitService._
    }

    def 'unknown patient maps to 422 with the contract error body'() {
        given:
        visitService.createVisit(_) >> { throw new PatientNotFoundException(45L) }

        expect:
        mockMvc.perform(post(ApiPaths.VisitPaths.VISITS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validCreateJson()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath('$.status').value(422))
                .andExpect(jsonPath('$.error').value('Unprocessable Entity'))
                .andExpect(jsonPath('$.message').value('Patient 45 not found'))
                .andExpect(jsonPath('$.path').value(ApiPaths.VisitPaths.VISITS))
    }

    def 'overlapping visit maps to 409'() {
        given:
        visitService.createVisit(_) >> { throw new VisitOverlapException(45L, START, END) }

        expect:
        mockMvc.perform(post(ApiPaths.VisitPaths.VISITS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validCreateJson()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath('$.status').value(409))
                .andExpect(jsonPath('$.error').value('Conflict'))
    }

    def 'patient service outage maps to 503 with a clear message'() {
        given:
        visitService.createVisit(_) >> {
            throw new PatientServiceUnavailableException('Patient service is unavailable, cannot verify patient 45; please retry later', null)
        }

        expect:
        mockMvc.perform(post(ApiPaths.VisitPaths.VISITS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validCreateJson()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath('$.status').value(503))
                .andExpect(jsonPath('$.error').value('Service Unavailable'))
                .andExpect(jsonPath('$.message').value(org.hamcrest.Matchers.containsString('unavailable')))
    }

    // ---------- PATCH /api/v1/visits/{id}/status ----------

    def 'status update returns 200 with the updated visit'() {
        given:
        visitService.updateStatus(123L, VisitStatus.COMPLETED) >> visitDto(VisitStatus.COMPLETED)

        expect:
        mockMvc.perform(patch(ApiPaths.VisitPaths.VISITS + '/123/status')
                .contentType(MediaType.APPLICATION_JSON)
                .content('{"status":"COMPLETED"}'))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$.status').value('COMPLETED'))
    }

    def 'illegal transition maps to 409'() {
        given:
        visitService.updateStatus(123L, VisitStatus.COMPLETED) >> {
            throw new IllegalStatusTransitionException(123L, VisitStatus.CANCELLED, VisitStatus.COMPLETED)
        }

        expect:
        mockMvc.perform(patch(ApiPaths.VisitPaths.VISITS + '/123/status')
                .contentType(MediaType.APPLICATION_JSON)
                .content('{"status":"COMPLETED"}'))
                .andExpect(status().isConflict())
    }

    def 'unknown status value returns 400'() {
        when:
        def result = mockMvc.perform(patch(ApiPaths.VisitPaths.VISITS + '/123/status')
                .contentType(MediaType.APPLICATION_JSON)
                .content('{"status":"DONE"}'))

        then:
        result.andExpect(status().isBadRequest())

        and:
        0 * visitService._
    }

    // ---------- GET ----------

    def 'get by id returns the visit'() {
        given:
        visitService.getVisit(123L) >> visitDto()

        expect:
        mockMvc.perform(get(ApiPaths.VisitPaths.VISITS + '/123'))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$.id').value(123))
    }

    def 'missing visit returns 404 with the contract error body'() {
        given:
        visitService.getVisit(999L) >> { throw new VisitNotFoundException(999L) }

        expect:
        mockMvc.perform(get(ApiPaths.VisitPaths.VISITS + '/999'))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath('$.status').value(404))
                .andExpect(jsonPath('$.error').value('Not Found'))
                .andExpect(jsonPath('$.message').value('Visit 999 not found'))
                .andExpect(jsonPath('$.path').value(ApiPaths.VisitPaths.VISITS + '/999'))
    }

    def 'list binds defaults and filters, returning totals'() {
        when:
        def result = mockMvc.perform(get(ApiPaths.VisitPaths.VISITS))

        then:
        1 * visitService.listVisits(new VisitListQuery(0, 20, null, null, null, null)) >>
                new VisitPageDto([visitDto()], 0, 20, 1L)
        result.andExpect(status().isOk())
                .andExpect(jsonPath('$.items.length()').value(1))
                .andExpect(jsonPath('$.totalElements').value(1))
                .andExpect(jsonPath('$.page').value(0))
                .andExpect(jsonPath('$.size').value(20))
    }

    def 'list passes explicit filters converted to UTC instants'() {
        when:
        def result = mockMvc.perform(get(ApiPaths.VisitPaths.VISITS)
                .param('page', '2').param('size', '5')
                .param('patientId', '45').param('status', 'SCHEDULED')
                .param('from', '2026-09-01T00:00:00+02:00')
                .param('to', '2026-09-30T00:00:00Z'))

        then:
        1 * visitService.listVisits(new VisitListQuery(2, 5, 45L, VisitStatus.SCHEDULED,
                Instant.parse('2026-08-31T22:00:00Z'), Instant.parse('2026-09-30T00:00:00Z'))) >>
                new VisitPageDto([], 2, 5, 0L)
        result.andExpect(status().isOk())
    }

    def 'invalid paging values return 400'() {
        when:
        def result = mockMvc.perform(get(ApiPaths.VisitPaths.VISITS).param('size', '0'))

        then:
        result.andExpect(status().isBadRequest())

        and:
        0 * visitService._
    }

    // ---------- fixtures ----------

    private static String validCreateJson() {
        '''{"patientId":45,"doctorName":"Dr. House",
            "startTime":"2026-09-01T10:00:00Z","endTime":"2026-09-01T10:30:00Z"}'''
    }

    private static VisitDto visitDto(VisitStatus status = VisitStatus.SCHEDULED) {
        new VisitDto(123L, 45L, 'Dr. House', START, END, status, 'checkup', START, START)
    }
}
