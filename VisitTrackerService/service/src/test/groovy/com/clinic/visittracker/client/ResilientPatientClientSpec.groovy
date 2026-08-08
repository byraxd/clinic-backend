package com.clinic.visittracker.client

import com.clinic.visittracker.client.dto.PatientResponse
import feign.FeignException
import feign.Request
import feign.RequestTemplate
import spock.lang.Specification

import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class ResilientPatientClientSpec extends Specification {

    PatientClient patientClient = Mock()
    PatientClientExecutor patientClientExecutor = new PatientClientExecutor(2, 4)

    ResilientPatientClient resilientPatientClient =
            new ResilientPatientClient(patientClient, patientClientExecutor)

    def cleanup() {
        patientClientExecutor.destroy()
    }

    def 'runs the blocking call on the dedicated pool, never on the ForkJoin common pool'() {
        given:
        String callingThread = null

        when:
        def patient = resilientPatientClient.findPatient(45L).get(5, TimeUnit.SECONDS)

        then:
        1 * patientClient.getPatient(45L) >> {
            callingThread = Thread.currentThread().name
            new PatientResponse(45L, 'John', 'Doe', 'j@d.com')
        }

        and:
        callingThread.startsWith('patient-client-')
        !callingThread.contains('ForkJoinPool.commonPool')
        patient.present
    }

    def 'maps 404 to an empty result on the dedicated pool'() {
        when:
        def patient = resilientPatientClient.findPatient(45L).get(5, TimeUnit.SECONDS)

        then:
        1 * patientClient.getPatient(45L) >> { throw notFound() }

        and:
        patient.empty
    }

    private static FeignException.NotFound notFound() {
        def request = Request.create(Request.HttpMethod.GET, '/api/v1/patients/45',
                [:], null, StandardCharsets.UTF_8, new RequestTemplate())
        new FeignException.NotFound('not found', request, null, [:])
    }
}
