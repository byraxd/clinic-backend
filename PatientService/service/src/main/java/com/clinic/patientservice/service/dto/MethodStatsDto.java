package com.clinic.patientservice.service.dto;

/**
 * Aggregated timing stats for one method, collected by the AOP timing aspect.
 */
public record MethodStatsDto(String method, long count, long totalMs, double avgMs, long maxMs) {
}
