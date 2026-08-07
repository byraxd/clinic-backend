package com.clinic.doctorservice.service.dto;

import java.util.List;

/**
 * One page of doctors plus the total matching count.
 */
public record DoctorPage(
        List<DoctorDto> content,
        int page,
        int size,
        long totalElements) {
}
