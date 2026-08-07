package com.clinic.patientservice.messaging;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.UUID;

/**
 * Payload of a {@code visit.completed} event — see CONTRACTS.md. Validated at the
 * listener boundary ({@code @Valid @Payload}); a violation is fatal and dead-letters
 * the message without retries.
 */
public record VisitCompletedEvent(
        @NotNull UUID eventId,
        @NotNull Long visitId,
        @NotNull Long patientId,
        @NotNull Instant completedAt) {
}
