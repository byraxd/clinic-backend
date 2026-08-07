package com.clinic.visittracker.controller.dto;

import java.util.List;

public record VisitPageResponse(
        List<VisitResponse> items,
        int page,
        int size,
        long totalElements) {
}
