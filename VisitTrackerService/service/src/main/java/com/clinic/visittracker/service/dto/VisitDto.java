package com.clinic.visittracker.service.dto;

import com.clinic.visittracker.entity.VisitStatus;

import java.time.Instant;

public record VisitDto(
        Long id,
        Long patientId,
        String doctorName,
        Instant startTime,
        Instant endTime,
        VisitStatus status,
        String reason,
        Instant createdAt,
        Instant updatedAt) {
}
