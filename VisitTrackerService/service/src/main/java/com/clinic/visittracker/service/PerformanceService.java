package com.clinic.visittracker.service;

import com.clinic.visittracker.service.dto.MethodPerformanceDto;

import java.util.List;

public interface PerformanceService {

    List<MethodPerformanceDto> getStats();

    void resetStats();
}
