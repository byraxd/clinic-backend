package com.clinic.visittracker.exception;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

/** Structured error body shared by all services — see CONTRACTS.md. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        List<FieldErrorEntry> fieldErrors) {

    public record FieldErrorEntry(String field, String message) {
    }
}
