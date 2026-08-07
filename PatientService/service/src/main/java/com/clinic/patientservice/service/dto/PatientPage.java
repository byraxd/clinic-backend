package com.clinic.patientservice.service.dto;

import java.util.List;

/**
 * One page of patients plus the total matching count.
 */
public record PatientPage(
        List<PatientDto> content,
        int page,
        int size,
        long totalElements) {
}
