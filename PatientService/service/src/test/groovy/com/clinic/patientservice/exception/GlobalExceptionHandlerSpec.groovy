package com.clinic.patientservice.exception

import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.ConstraintViolationException
import jakarta.validation.Validation
import jakarta.validation.constraints.NotBlank
import org.springframework.http.HttpStatus
import org.springframework.http.HttpInputMessage
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.validation.BeanPropertyBindingResult
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import spock.lang.Specification

class GlobalExceptionHandlerSpec extends Specification {

    GlobalExceptionHandler handler = new GlobalExceptionHandler()

    HttpServletRequest request = Stub(HttpServletRequest) {
        getRequestURI() >> "/api/patients/99"
        getMethod() >> "GET"
    }

    def "PatientNotFoundException maps to 404 with the exception message"() {
        when:
        def response = handler.handleNotFound(new PatientNotFoundException(99L), request)

        then:
        response.statusCode == HttpStatus.NOT_FOUND
        with(response.body) {
            status() == 404
            error() == "Not Found"
            message() == "Patient 99 not found"
            path() == "/api/patients/99"
            timestamp() != null
            fieldErrors() == null
        }
    }

    def "EmailConflictException maps to 409 with the exception message"() {
        when:
        def response = handler.handleConflict(new EmailConflictException("taken@example.com"), request)

        then:
        response.statusCode == HttpStatus.CONFLICT
        with(response.body) {
            status() == 409
            error() == "Conflict"
            message() == "Email taken@example.com is already in use"
            fieldErrors() == null
        }
    }

    def "body validation failure maps to 400 with one entry per field error"() {
        given:
        def bindingResult = new BeanPropertyBindingResult(new Sample(), "patientRequest")
        bindingResult.rejectValue("email", "NotBlank", "must not be blank")
        def ex = new MethodArgumentNotValidException(null, bindingResult)

        when:
        def response = handler.handleValidation(ex, request)

        then:
        response.statusCode == HttpStatus.BAD_REQUEST
        with(response.body) {
            message() == "Validation failed"
            fieldErrors() == [new ErrorResponse.FieldError("email", "must not be blank")]
        }
    }

    def "constraint violations map to 400 with property path and message"() {
        given: "a real violation produced by the jakarta validator"
        def validator = Validation.buildDefaultValidatorFactory().validator
        def violations = validator.validate(new Sample(email: " "))
        def ex = new ConstraintViolationException(violations)

        when:
        def response = handler.handleConstraintViolation(ex, request)

        then:
        response.statusCode == HttpStatus.BAD_REQUEST
        with(response.body) {
            message() == "Validation failed"
            fieldErrors() == [new ErrorResponse.FieldError("email", "must not be blank")]
        }
    }

    def "malformed requests map to 400 with a generic message"() {
        when:
        def response = handler.handleBadRequest(ex, request)

        then:
        response.statusCode == HttpStatus.BAD_REQUEST
        response.body.message() == "Malformed request"
        response.body.fieldErrors() == null

        where:
        ex << [
                new HttpMessageNotReadableException("bad json", Stub(HttpInputMessage)),
                new MethodArgumentTypeMismatchException("abc", Long, "id", null, new NumberFormatException("abc")),
        ]
    }

    def "any unexpected exception maps to 500 without leaking its message"() {
        when:
        def response = handler.handleUnexpected(new IllegalStateException("db credentials: hunter2"), request)

        then:
        response.statusCode == HttpStatus.INTERNAL_SERVER_ERROR
        with(response.body) {
            status() == 500
            error() == "Internal Server Error"
            message() == "Unexpected error"
            path() == "/api/patients/99"
        }
    }

    // --- fixtures ---

    static class Sample {
        @NotBlank(message = "must not be blank")
        String email
    }
}
