package com.clinic.doctorservice.service.dto;

import java.time.Instant;

/**
 * Service-layer view of a doctor. Also the value cached in Redis.
 */
public record DoctorDto(
        Long id,
        String firstName,
        String lastName,
        String specialization,
        String email,
        String phone,
        Instant createdAt,
        Instant updatedAt) {
}
