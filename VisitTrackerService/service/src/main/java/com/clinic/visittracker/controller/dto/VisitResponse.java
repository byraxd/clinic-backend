package com.clinic.visittracker.controller.dto;

import com.clinic.visittracker.entity.VisitStatus;

import java.time.OffsetDateTime;

public record VisitResponse(
        Long id,
        Long patientId,
        String doctorName,
        OffsetDateTime startTime,
        OffsetDateTime endTime,
        VisitStatus status,
        String reason,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {
}
