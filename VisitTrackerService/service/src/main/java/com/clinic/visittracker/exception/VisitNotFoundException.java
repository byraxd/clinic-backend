package com.clinic.visittracker.exception;

public class VisitNotFoundException extends RuntimeException {

    public VisitNotFoundException(long visitId) {
        super("Visit " + visitId + " not found");
    }
}
