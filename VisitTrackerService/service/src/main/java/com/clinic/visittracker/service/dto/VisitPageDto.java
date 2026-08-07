package com.clinic.visittracker.service.dto;

import java.util.List;

public record VisitPageDto(
        List<VisitDto> items,
        int page,
        int size,
        long totalElements) {
}
