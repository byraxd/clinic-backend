package com.clinic.patientservice.messaging

import com.clinic.patientservice.service.PatientService
import spock.lang.Specification

import java.time.Instant

class VisitCompletedListenerSpec extends Specification {

    PatientService patientService = Mock()

    VisitCompletedListener listener = new VisitCompletedListener(patientService)

    def "a converted event is delegated to the service as-is"() {
        given:
        def eventId = UUID.fromString("9c1e2a34-0000-0000-0000-000000000001")
        def completedAt = Instant.parse("2026-08-06T14:30:00Z")

        when:
        listener.onVisitCompleted(new VisitCompletedEvent(eventId, 123L, 45L, completedAt))

        then:
        1 * patientService.applyVisitCompleted(eventId, 45L, completedAt)
    }

    def "a processing failure propagates so the container's retry and DLQ policy can engage"() {
        given: "no try/catch in the listener — error handling is the container's job"
        patientService.applyVisitCompleted(*_) >> { throw new IllegalStateException("db down") }

        when:
        listener.onVisitCompleted(new VisitCompletedEvent(UUID.randomUUID(), 123L, 45L, Instant.now()))

        then:
        thrown(IllegalStateException)
    }
}
