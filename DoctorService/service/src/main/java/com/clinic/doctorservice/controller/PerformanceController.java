package com.clinic.doctorservice.controller;

import com.clinic.doctorservice.controller.dto.MethodStatsResponse;
import com.clinic.doctorservice.mapper.PerformanceResponseMapper;
import com.clinic.doctorservice.service.PerformanceStatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class PerformanceController {

    private final PerformanceStatsService performanceStatsService;
    private final PerformanceResponseMapper responseMapper;

    @GetMapping(ApiPaths.PerformancePaths.PERFORMANCE)
    public List<MethodStatsResponse> getStats() {
        return responseMapper.toResponses(performanceStatsService.getStats());
    }

    @DeleteMapping(ApiPaths.PerformancePaths.PERFORMANCE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset() {
        performanceStatsService.reset();
    }
}
