package com.clinic.visittracker.it.client

import com.clinic.visittracker.client.PatientGateway
import com.clinic.visittracker.exception.PatientNotFoundException
import com.clinic.visittracker.exception.PatientServiceUnavailableException
import com.clinic.visittracker.it.BaseSpecification
import org.springframework.beans.factory.annotation.Autowired

/**
 * Drives the client-side port {@link PatientGateway} directly against the
 * WireMock PatientService stub: exception mapping and the resilience behaviour
 * (retry attempts, no retry on 404) below the service layer.
 */
class PatientGatewaySpec extends BaseSpecification {

    @Autowired
    PatientGateway patientGateway

    def 'an existing patient passes silently with a single downstream call'() {
        given:
        stubPatientExists(45L)

        when:
        patientGateway.ensurePatientExists(45L)

        then:
        noExceptionThrown()
        patientStubRequestCount() == 1
    }

    def 'a missing patient throws PatientNotFoundException and is never retried (404 is a business answer)'() {
        given:
        stubPatientMissing(77L)

        when:
        patientGateway.ensurePatientExists(77L)

        then:
        def e = thrown(PatientNotFoundException)
        e.message == 'Patient 77 not found'
        patientStubRequestCount() == 1
    }

    def 'a failing downstream throws PatientServiceUnavailableException after the configured retries'() {
        given:
        stubPatientServiceFailing(66L)

        when:
        patientGateway.ensurePatientExists(66L)

        then:
        def e = thrown(PatientServiceUnavailableException)
        e.message.contains('unavailable')
        e.message.contains('66')

        and: 'retry max-attempts=3 means exactly three downstream calls'
        patientStubRequestCount() == 3
    }
}
