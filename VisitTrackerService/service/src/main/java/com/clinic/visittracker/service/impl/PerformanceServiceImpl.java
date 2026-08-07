package com.clinic.visittracker.service.impl;

import com.clinic.visittracker.aop.PerformanceStatsRegistry;
import com.clinic.visittracker.service.PerformanceService;
import com.clinic.visittracker.service.dto.MethodPerformanceDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PerformanceServiceImpl implements PerformanceService {

    private final PerformanceStatsRegistry statsRegistry;

    @Override
    public List<MethodPerformanceDto> getStats() {
        return statsRegistry.snapshot().stream()
                .map(s -> new MethodPerformanceDto(s.method(), s.count(), s.totalMs(), s.avgMs(), s.maxMs()))
                .toList();
    }

    @Override
    public void resetStats() {
        statsRegistry.reset();
    }
}
