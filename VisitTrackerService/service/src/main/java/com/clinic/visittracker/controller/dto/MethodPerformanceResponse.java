package com.clinic.visittracker.controller.dto;

public record MethodPerformanceResponse(
        String method,
        long count,
        long totalMs,
        double avgMs,
        long maxMs) {
}
