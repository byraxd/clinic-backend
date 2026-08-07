package com.clinic.visittracker.client

import com.clinic.visittracker.client.dto.PatientResponse
import com.clinic.visittracker.exception.PatientNotFoundException
import com.clinic.visittracker.exception.PatientServiceUnavailableException
import spock.lang.Specification

import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeoutException

class PatientGatewayImplSpec extends Specification {

    ResilientPatientClient resilientPatientClient = Mock()
    def gateway = new PatientGatewayImpl(resilientPatientClient)

    def 'passes silently when the patient exists'() {
        given:
        resilientPatientClient.findPatient(45L) >>
                CompletableFuture.completedFuture(Optional.of(new PatientResponse(45L, 'John', 'Doe', 'j@d.com')))

        when:
        gateway.ensurePatientExists(45L)

        then:
        noExceptionThrown()
    }

    def 'maps a downstream 404 to PatientNotFoundException'() {
        given:
        resilientPatientClient.findPatient(45L) >> CompletableFuture.completedFuture(Optional.empty())

        when:
        gateway.ensurePatientExists(45L)

        then:
        def e = thrown(PatientNotFoundException)
        e.message == 'Patient 45 not found'
    }

    def 'maps an asynchronously failed call (timeout, connection error) to 503'() {
        given:
        resilientPatientClient.findPatient(45L) >>
                CompletableFuture.failedFuture(new TimeoutException('patientService timed out'))

        when:
        gateway.ensurePatientExists(45L)

        then:
        def e = thrown(PatientServiceUnavailableException)
        e.message.contains('unavailable')
    }

    def 'maps a synchronous resilience rejection (open circuit) to 503'() {
        given:
        resilientPatientClient.findPatient(45L) >> { throw new RuntimeException('CircuitBreaker patientService is OPEN') }

        when:
        gateway.ensurePatientExists(45L)

        then:
        thrown(PatientServiceUnavailableException)
    }
}
