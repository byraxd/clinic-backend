package com.clinic.visittracker.it

import com.clinic.visittracker.VisitTrackerApplication
import com.clinic.visittracker.it.util.DatabaseHelper
import com.clinic.visittracker.it.config.PostgresContainerInitializer
import com.clinic.visittracker.it.config.RabbitMQContainerInitializer
import com.github.tomakehurst.wiremock.WireMockServer
import com.github.tomakehurst.wiremock.client.WireMock
import com.github.tomakehurst.wiremock.core.WireMockConfiguration
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.context.annotation.Import
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import spock.lang.Specification

import javax.sql.DataSource

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT

/**
 * Shared base for all ITs: one cached Spring context, Testcontainers via
 * {@link PostgresContainerInitializer} + {@link RabbitMQContainerInitializer}, WireMock standing in for PatientService.
 * Resilience timings are shrunk so circuit-breaker scenarios finish quickly.
 */
@SpringBootTest(classes = VisitTrackerApplication, webEnvironment = RANDOM_PORT,
        properties = [
                // no Consul in tests (per CONTRACTS.md); Feign uses the WireMock direct URL below
                'spring.cloud.consul.enabled=false',
                'outbox.relay.delay-ms=200',
                'resilience4j.circuitbreaker.instances.patientService.minimum-number-of-calls=4',
                // long enough that an opened circuit cannot slip to HALF_OPEN mid-test;
                // setup() resets the breaker so state never leaks between tests
                'resilience4j.circuitbreaker.instances.patientService.wait-duration-in-open-state=60s',
                'resilience4j.retry.instances.patientService.wait-duration=50ms',
                'resilience4j.timelimiter.instances.patientService.timeout-duration=1s',
                'spring.cloud.openfeign.client.config.patient-service.connect-timeout=500',
                'spring.cloud.openfeign.client.config.patient-service.read-timeout=800'])
@Import([PostgresContainerInitializer, RabbitMQContainerInitializer])
abstract class BaseSpecification extends Specification {

    protected static final WireMockServer PATIENT_SERVICE_STUB =
            new WireMockServer(WireMockConfiguration.options().dynamicPort())

    static {
        PATIENT_SERVICE_STUB.start()
    }

    @DynamicPropertySource
    static void patientServiceUrl(DynamicPropertyRegistry registry) {
        registry.add('clients.patient-service.url') { "http://localhost:${PATIENT_SERVICE_STUB.port()}".toString() }
    }

    @Autowired
    protected TestRestTemplate restTemplate

    @Autowired
    protected DataSource dataSource

    @Autowired
    protected CircuitBreakerRegistry circuitBreakerRegistry

    protected DatabaseHelper databaseHelper

    def setup() {
        databaseHelper = new DatabaseHelper(dataSource)
        databaseHelper.cleanDatabase()
        PATIENT_SERVICE_STUB.resetAll()
        // one test's opened circuit must never leak into another test
        circuitBreakerRegistry.circuitBreaker('patientService').reset()
    }

    // ---------- PatientService stubbing ----------

    protected void stubPatientExists(long patientId) {
        PATIENT_SERVICE_STUB.stubFor(WireMock.get(WireMock.urlEqualTo("/api/v1/patients/${patientId}"))
                .willReturn(WireMock.okJson(
                        """{"id":${patientId},"firstName":"John","lastName":"Doe","email":"john.doe@example.com"}""")))
    }

    protected void stubPatientMissing(long patientId) {
        PATIENT_SERVICE_STUB.stubFor(WireMock.get(WireMock.urlEqualTo("/api/v1/patients/${patientId}"))
                .willReturn(WireMock.jsonResponse(
                        """{"timestamp":"2026-08-06T14:30:00Z","status":404,"error":"Not Found",
                            "message":"Patient ${patientId} not found","path":"/api/v1/patients/${patientId}"}""", 404)))
    }

    protected void stubPatientServiceFailing(long patientId) {
        PATIENT_SERVICE_STUB.stubFor(WireMock.get(WireMock.urlEqualTo("/api/v1/patients/${patientId}"))
                .willReturn(WireMock.serverError()))
    }

    protected int patientStubRequestCount() {
        PATIENT_SERVICE_STUB.findAll(WireMock.getRequestedFor(WireMock.urlMatching('/api/v1/patients/.*'))).size()
    }

    // ---------- request helpers ----------

    protected static Map createVisitBody(long patientId, String start, String end,
                                         String doctorName = 'Dr. House', String reason = 'checkup') {
        [patientId: patientId, doctorName: doctorName, startTime: start, endTime: end, reason: reason]
    }
}
