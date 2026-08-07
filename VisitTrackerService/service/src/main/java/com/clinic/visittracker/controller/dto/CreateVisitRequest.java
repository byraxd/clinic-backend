package com.clinic.visittracker.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public record CreateVisitRequest(
        @NotNull @Positive Long patientId,
        @NotBlank @Size(max = 255) String doctorName,
        @NotNull OffsetDateTime startTime,
        @NotNull OffsetDateTime endTime,
        @Size(max = 2000) String reason) {
}
