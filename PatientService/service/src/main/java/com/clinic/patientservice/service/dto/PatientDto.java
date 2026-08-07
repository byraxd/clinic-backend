package com.clinic.patientservice.service.dto;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Service-layer view of a patient. Also the value cached in Redis.
 */
public record PatientDto(
        Long id,
        String firstName,
        String lastName,
        LocalDate dateOfBirth,
        String email,
        String phone,
        LocalDate lastVisitDate,
        Instant createdAt,
        Instant updatedAt) {
}
