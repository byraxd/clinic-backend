package com.clinic.visittracker.exception;

import java.time.Instant;

public class VisitOverlapException extends RuntimeException {

    public VisitOverlapException(long patientId, Instant startTime, Instant endTime) {
        super("Patient %d already has a visit overlapping %s - %s".formatted(patientId, startTime, endTime));
    }
}
