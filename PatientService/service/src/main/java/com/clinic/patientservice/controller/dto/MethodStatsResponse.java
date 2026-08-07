package com.clinic.patientservice.controller.dto;

public record MethodStatsResponse(String method, long count, long totalMs, double avgMs, long maxMs) {
}
