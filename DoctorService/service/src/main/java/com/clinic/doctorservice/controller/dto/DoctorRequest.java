package com.clinic.doctorservice.controller.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST and PUT /api/v1/doctors.
 */
public record DoctorRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotBlank @Size(max = 100) String specialization,
        @NotBlank @Email @Size(max = 255) String email,
        @Size(max = 32) String phone) {
}
