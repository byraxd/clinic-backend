package com.clinic.doctorservice.controller.dto;

public record MethodStatsResponse(String method, long count, long totalMs, double avgMs, long maxMs) {
}
