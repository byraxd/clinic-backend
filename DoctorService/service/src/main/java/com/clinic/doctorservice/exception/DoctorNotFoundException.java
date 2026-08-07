package com.clinic.doctorservice.exception;

public class DoctorNotFoundException extends RuntimeException {

    public DoctorNotFoundException(Long id) {
        super("Doctor " + id + " not found");
    }
}
