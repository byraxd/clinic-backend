package com.clinic.patientservice.controller.dto;

import java.time.Instant;
import java.time.LocalDate;

public record PatientResponse(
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
