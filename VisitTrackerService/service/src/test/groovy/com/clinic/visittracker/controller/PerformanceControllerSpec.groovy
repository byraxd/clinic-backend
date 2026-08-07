package com.clinic.visittracker.controller

import com.clinic.visittracker.mapper.PerformanceResponseMapperImpl
import com.clinic.visittracker.service.PerformanceService
import com.clinic.visittracker.service.dto.MethodPerformanceDto
import org.spockframework.spring.SpringBean
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import spock.lang.Specification

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

@WebMvcTest(PerformanceController)
@Import(PerformanceResponseMapperImpl)
class PerformanceControllerSpec extends Specification {

    @Autowired
    MockMvc mockMvc

    @SpringBean
    PerformanceService performanceService = Mock()

    def 'returns aggregated per-method stats as JSON'() {
        given:
        performanceService.getStats() >> [
                new MethodPerformanceDto('VisitServiceImpl.createVisit', 3, 60, 20.0d, 30),
                new MethodPerformanceDto('VisitDaoJdbc.findById', 1, 5, 5.0d, 5)]

        expect:
        mockMvc.perform(get(ApiPaths.PerformancePaths.PERFORMANCE))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$.length()').value(2))
                .andExpect(jsonPath('$[0].method').value('VisitServiceImpl.createVisit'))
                .andExpect(jsonPath('$[0].count').value(3))
                .andExpect(jsonPath('$[0].totalMs').value(60))
                .andExpect(jsonPath('$[0].avgMs').value(20.0d))
                .andExpect(jsonPath('$[0].maxMs').value(30))
    }

    def 'reset returns 204 and delegates to the service'() {
        when:
        def result = mockMvc.perform(delete(ApiPaths.PerformancePaths.PERFORMANCE))

        then:
        result.andExpect(status().isNoContent())
        1 * performanceService.resetStats()
    }
}
