package com.clinic.patientservice.service;

import com.clinic.patientservice.service.dto.MethodStatsDto;

import java.util.List;

public interface PerformanceStatsService {

    /**
     * Snapshot of the per-method timing stats accumulated since startup or last reset.
     */
    List<MethodStatsDto> getStats();

    /**
     * Clears all accumulated stats.
     */
    void reset();
}
