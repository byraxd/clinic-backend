package com.clinic.visittracker.messaging;

import java.time.Instant;
import java.util.UUID;

/** Payload of the {@code visit.completed} event — see CONTRACTS.md. */
public record VisitCompletedEvent(
        UUID eventId,
        Long visitId,
        Long patientId,
        Instant completedAt) {
}
