package com.clinic.visittracker.service.dto;

import com.clinic.visittracker.entity.VisitStatus;

import java.time.Instant;

public record VisitListQuery(
        int page,
        int size,
        Long patientId,
        VisitStatus status,
        Instant fromTime,
        Instant toTime) {
}
