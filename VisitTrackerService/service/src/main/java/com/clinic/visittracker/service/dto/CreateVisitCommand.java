package com.clinic.visittracker.service.dto;

import java.time.Instant;

/** Timestamps already normalized to UTC instants at the API boundary. */
public record CreateVisitCommand(
        Long patientId,
        String doctorName,
        Instant startTime,
        Instant endTime,
        String reason) {
}
