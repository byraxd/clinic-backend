package com.clinic.visittracker.controller;

import com.clinic.visittracker.controller.dto.MethodPerformanceResponse;
import com.clinic.visittracker.mapper.PerformanceResponseMapper;
import com.clinic.visittracker.service.PerformanceService;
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

    private final PerformanceService performanceService;
    private final PerformanceResponseMapper performanceResponseMapper;

    @GetMapping(ApiPaths.PerformancePaths.PERFORMANCE)
    public List<MethodPerformanceResponse> getStats() {
        return performanceResponseMapper.toResponses(performanceService.getStats());
    }

    @DeleteMapping(ApiPaths.PerformancePaths.PERFORMANCE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetStats() {
        performanceService.resetStats();
    }
}
