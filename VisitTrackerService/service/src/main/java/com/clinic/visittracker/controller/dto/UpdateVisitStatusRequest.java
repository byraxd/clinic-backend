package com.clinic.visittracker.controller.dto;

import com.clinic.visittracker.entity.VisitStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateVisitStatusRequest(
        @NotNull VisitStatus status) {
}
