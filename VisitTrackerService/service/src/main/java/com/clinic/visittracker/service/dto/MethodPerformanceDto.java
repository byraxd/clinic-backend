package com.clinic.visittracker.service.dto;

public record MethodPerformanceDto(
        String method,
        long count,
        long totalMs,
        double avgMs,
        long maxMs) {
}
