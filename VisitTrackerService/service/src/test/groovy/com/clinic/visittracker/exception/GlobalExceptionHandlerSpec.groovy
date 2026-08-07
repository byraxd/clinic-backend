package com.clinic.visittracker.exception

import com.clinic.visittracker.entity.VisitStatus
import jakarta.servlet.http.HttpServletRequest
import org.springframework.core.MethodParameter
import org.springframework.validation.BeanPropertyBindingResult
import org.springframework.validation.FieldError
import org.springframework.web.bind.MethodArgumentNotValidException
import spock.lang.Specification

import java.time.Instant

class GlobalExceptionHandlerSpec extends Specification {

    def handler = new GlobalExceptionHandler()

    HttpServletRequest request = Stub {
        getRequestURI() >> '/api/v1/visits/9'
        getMethod() >> 'POST'
    }

    def 'VisitNotFoundException maps to 404 with the error contract body'() {
        when:
        def response = handler.handleNotFound(new VisitNotFoundException(9L), request)

        then:
        response.statusCode.value() == 404
        with(response.body) {
            status() == 404
            error() == 'Not Found'
            message() == 'Visit 9 not found'
            path() == '/api/v1/visits/9'
            fieldErrors() == null
            timestamp() != null
        }
    }

    def 'VisitOverlapException maps to 409'() {
        given:
        def ex = new VisitOverlapException(45L,
                Instant.parse('2026-09-01T10:00:00Z'), Instant.parse('2026-09-01T10:30:00Z'))

        when:
        def response = handler.handleConflict(ex, request)

        then:
        response.statusCode.value() == 409
        response.body.error() == 'Conflict'
        response.body.message().contains('already has a visit overlapping')
    }

    def 'IllegalStatusTransitionException maps to 409'() {
        given:
        def ex = new IllegalStatusTransitionException(9L, VisitStatus.CANCELLED, VisitStatus.COMPLETED)

        when:
        def response = handler.handleConflict(ex, request)

        then:
        response.statusCode.value() == 409
        response.body.message().contains('cannot transition from CANCELLED to COMPLETED')
    }

    def 'InvalidVisitTimeException maps to 400'() {
        when:
        def response = handler.handleBadRequest(new InvalidVisitTimeException('endTime must be after startTime'), request)

        then:
        response.statusCode.value() == 400
        response.body.error() == 'Bad Request'
        response.body.message() == 'endTime must be after startTime'
    }

    def 'PatientNotFoundException maps to 422'() {
        when:
        def response = handler.handleUnknownPatient(new PatientNotFoundException(45L), request)

        then:
        response.statusCode.value() == 422
        response.body.error() == 'Unprocessable Entity'
        response.body.message() == 'Patient 45 not found'
    }

    def 'PatientServiceUnavailableException maps to 503'() {
        given:
        def ex = new PatientServiceUnavailableException('Patient service is unavailable', new RuntimeException('boom'))

        when:
        def response = handler.handleUnavailable(ex, request)

        then:
        response.statusCode.value() == 503
        response.body.error() == 'Service Unavailable'
        response.body.message() == 'Patient service is unavailable'
    }

    def 'bean validation failure maps to 400 with per-field errors'() {
        given:
        def binding = new BeanPropertyBindingResult(new Object(), 'createVisitRequest')
        binding.addError(new FieldError('createVisitRequest', 'doctorName', 'must not be blank'))
        binding.addError(new FieldError('createVisitRequest', 'patientId', 'must not be null'))
        def method = GlobalExceptionHandlerSpec.getDeclaredMethod('sampleTarget', String)
        def ex = new MethodArgumentNotValidException(new MethodParameter(method, 0), binding)

        when:
        def response = handler.handleValidation(ex, request)

        then:
        response.statusCode.value() == 400
        response.body.message() == 'Validation failed'
        response.body.fieldErrors()*.field() == ['doctorName', 'patientId']
        response.body.fieldErrors()*.message() == ['must not be blank', 'must not be null']
    }

    def 'any unexpected exception maps to 500 without leaking internals'() {
        when:
        def response = handler.handleUnexpected(new IllegalStateException('secret jdbc url'), request)

        then:
        response.statusCode.value() == 500
        response.body.error() == 'Internal Server Error'
        response.body.message() == 'Unexpected internal error'
        !response.body.message().contains('secret')
    }

    @SuppressWarnings('unused')
    private static void sampleTarget(String argument) {
        // reflection target for building a real MethodArgumentNotValidException
    }
}
