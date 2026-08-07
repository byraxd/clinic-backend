package com.clinic.patientservice.service.impl;

import com.clinic.patientservice.aop.MethodStatsRegistry;
import com.clinic.patientservice.service.PerformanceStatsService;
import com.clinic.patientservice.service.dto.MethodStatsDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PerformanceStatsServiceImpl implements PerformanceStatsService {

    private final MethodStatsRegistry statsRegistry;

    @Override
    public List<MethodStatsDto> getStats() {
        return statsRegistry.snapshot().stream()
                .map(stats -> new MethodStatsDto(
                        stats.method(), stats.count(), stats.totalMs(), stats.avgMs(), stats.maxMs()))
                .toList();
    }

    @Override
    public void reset() {
        statsRegistry.reset();
    }
}
