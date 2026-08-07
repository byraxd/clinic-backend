package com.clinic.patientservice.controller

import com.clinic.patientservice.mapper.PerformanceResponseMapperImpl
import com.clinic.patientservice.service.PerformanceStatsService
import com.clinic.patientservice.service.dto.MethodStatsDto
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
    PerformanceStatsService performanceStatsService = Mock()

    def "GET returns the aggregated stats as JSON"() {
        given:
        performanceStatsService.getStats() >> [
                new MethodStatsDto("PatientDao.findById(..)", 3, 30, 10.0d, 20),
        ]

        expect:
        mockMvc.perform(get(ApiPaths.PerformancePaths.PERFORMANCE))
                .andExpect(status().isOk())
                .andExpect(jsonPath('$[0].method').value("PatientDao.findById(..)"))
                .andExpect(jsonPath('$[0].count').value(3))
                .andExpect(jsonPath('$[0].totalMs').value(30))
                .andExpect(jsonPath('$[0].avgMs').value(10.0d))
                .andExpect(jsonPath('$[0].maxMs').value(20))
    }

    def "DELETE resets the stats and returns 204"() {
        when:
        def result = mockMvc.perform(delete(ApiPaths.PerformancePaths.PERFORMANCE))

        then:
        1 * performanceStatsService.reset()
        result.andExpect(status().isNoContent())
    }
}
