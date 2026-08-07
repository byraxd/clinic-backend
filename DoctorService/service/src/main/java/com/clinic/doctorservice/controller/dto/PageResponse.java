package com.clinic.doctorservice.controller.dto;

import java.util.List;

public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements) {
}
