package com.clinic.visittracker.exception;

public class PatientNotFoundException extends RuntimeException {

    public PatientNotFoundException(long patientId) {
        super("Patient " + patientId + " not found");
    }
}
