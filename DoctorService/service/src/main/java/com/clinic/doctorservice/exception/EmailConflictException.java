package com.clinic.doctorservice.exception;

public class EmailConflictException extends RuntimeException {

    public EmailConflictException(String email) {
        super("Email " + email + " is already in use");
    }
}
