package com.clinic.doctorservice.controller.dto;

import java.time.Instant;

public record DoctorResponse(
        Long id,
        String firstName,
        String lastName,
        String specialization,
        String email,
        String phone,
        Instant createdAt,
        Instant updatedAt) {
}
