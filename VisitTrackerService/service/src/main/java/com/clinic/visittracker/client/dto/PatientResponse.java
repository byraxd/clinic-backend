package com.clinic.visittracker.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Subset of PatientService's GET /api/v1/patients/{id} body — see CONTRACTS.md. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PatientResponse(Long id, String firstName, String lastName, String email) {
}
