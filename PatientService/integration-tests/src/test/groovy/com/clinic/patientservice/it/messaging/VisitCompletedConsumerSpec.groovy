package com.clinic.patientservice.it.messaging

import com.clinic.patientservice.controller.ApiPaths
import com.clinic.patientservice.it.BaseSpecification
import com.clinic.patientservice.messaging.MessagingConstants
import groovy.json.JsonOutput
import org.springframework.amqp.core.Message
import org.springframework.amqp.core.MessageProperties
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.client.TestRestTemplate

import java.time.LocalDate

import static java.util.concurrent.TimeUnit.SECONDS
import static org.awaitility.Awaitility.await

class VisitCompletedConsumerSpec extends BaseSpecification {

    // transient failures back off 500ms + 1000ms before the DLQ republish, so anything
    // dead-lettered faster than this cannot have been retried
    static final long MIN_RETRY_PATH_MS = 1400

    @Autowired
    RabbitTemplate rabbitTemplate

    @Autowired
    TestRestTemplate restTemplate

    def setup() {
        drainDlq()
    }

    def "visit.completed event updates last_visit_date and the listener shows up in performance stats"() {
        given:
        def patientId = databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")

        when:
        publish(event(UUID.randomUUID(), patientId, "2026-08-01T10:00:00Z"))

        then:
        await().atMost(15, SECONDS).until {
            databaseHelper.lastVisitDate(patientId) == LocalDate.parse("2026-08-01")
        }
        databaseHelper.processedEventCount() == 1

        and: "the messaging boundary is observable via the performance endpoint"
        def stats = restTemplate.getForEntity(ApiPaths.PerformancePaths.PERFORMANCE, List)
        stats.body.any { it.method.contains("VisitCompletedListener.onVisitCompleted") }
    }

    def "the same eventId delivered twice is applied exactly once and causes no error"() {
        given:
        def patientId = databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")
        def barrierPatientId = databaseHelper.insertPatient("Barrier", "Person", "barrier@example.com")
        def eventId = UUID.randomUUID()
        def payload = event(eventId, patientId, "2026-08-01T10:00:00Z")

        when: "the same event is delivered twice"
        publish(payload)
        await().atMost(15, SECONDS).until {
            databaseHelper.lastVisitDate(patientId) == LocalDate.parse("2026-08-01")
        }
        publish(payload)

        and: "a later event for another patient acts as an ordering barrier"
        publish(event(UUID.randomUUID(), barrierPatientId, "2026-08-02T10:00:00Z"))
        await().atMost(15, SECONDS).until {
            databaseHelper.lastVisitDate(barrierPatientId) == LocalDate.parse("2026-08-02")
        }

        then: "the duplicate was consumed but processed only once"
        databaseHelper.processedEventCount() == 2
        databaseHelper.lastVisitDate(patientId) == LocalDate.parse("2026-08-01")

        and: "nothing was dead-lettered"
        rabbitTemplate.receive(MessagingConstants.DEAD_LETTER_QUEUE) == null
    }

    def "a malformed JSON message is dead-lettered immediately, without retries"() {
        given:
        def patientId = databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")

        when:
        def publishedAt = System.currentTimeMillis()
        publish("this is not json at all")
        def deadLetter = rabbitTemplate.receive(MessagingConstants.DEAD_LETTER_QUEUE, 15000)
        def elapsedMs = System.currentTimeMillis() - publishedAt

        then: "the original body arrives on the DLQ with exception headers"
        deadLetter != null
        new String(deadLetter.body) == "this is not json at all"
        deadLetter.messageProperties.headers["x-exception-message"] != null
        deadLetter.messageProperties.headers["x-exception-stacktrace"] != null

        and: "fatal path skipped the retry backoff (which alone would take >= 1.5s)"
        elapsedMs < MIN_RETRY_PATH_MS

        and: "the consumer keeps processing subsequent valid events"
        publish(event(UUID.randomUUID(), patientId, "2026-08-03T10:00:00Z"))
        await().atMost(15, SECONDS).until {
            databaseHelper.lastVisitDate(patientId) == LocalDate.parse("2026-08-03")
        }
    }

    def "an event failing bean validation is dead-lettered without touching the database"() {
        when: "valid JSON but eventId/patientId/completedAt missing"
        def publishedAt = System.currentTimeMillis()
        publish(JsonOutput.toJson([visitId: 123]))
        def deadLetter = rabbitTemplate.receive(MessagingConstants.DEAD_LETTER_QUEUE, 15000)
        def elapsedMs = System.currentTimeMillis() - publishedAt

        then:
        deadLetter != null
        deadLetter.messageProperties.headers["x-exception-message"] != null
        elapsedMs < MIN_RETRY_PATH_MS
        databaseHelper.processedEventCount() == 0
    }

    def "a transient failure is retried with backoff and then republished with exception headers"() {
        when: "an event for an unknown patient — processing fails, classified retryable"
        def publishedAt = System.currentTimeMillis()
        publish(event(UUID.randomUUID(), 424242L, "2026-08-01T10:00:00Z"))
        def deadLetter = rabbitTemplate.receive(MessagingConstants.DEAD_LETTER_QUEUE, 20000)
        def elapsedMs = System.currentTimeMillis() - publishedAt

        then: "the DLQ message carries the exception headers added by RepublishMessageRecoverer"
        deadLetter != null
        (deadLetter.messageProperties.headers["x-exception-message"] as String).contains("424242")
        deadLetter.messageProperties.headers["x-exception-stacktrace"] != null

        and: "all 3 attempts with exponential backoff (500ms + 1000ms) happened first"
        elapsedMs >= MIN_RETRY_PATH_MS

        and: "the failed transaction left no idempotency claim behind"
        databaseHelper.processedEventCount() == 0
    }

    def "the queue binding is scoped to the visit.completed routing key"() {
        given:
        def patientId = databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")

        when: "an event is published to the same exchange under an unrelated routing key"
        def properties = new MessageProperties(contentType: "application/json")
        rabbitTemplate.send(MessagingConstants.VISIT_EVENTS_EXCHANGE, "visit.cancelled",
                new Message(event(UUID.randomUUID(), patientId, "2026-08-01T10:00:00Z").bytes, properties))

        and: "a properly routed barrier event proves the consumer is alive"
        publish(event(UUID.randomUUID(), patientId, "2026-08-02T10:00:00Z"))
        await().atMost(15, SECONDS).until {
            databaseHelper.lastVisitDate(patientId) == LocalDate.parse("2026-08-02")
        }

        then: "only the correctly routed event was processed"
        databaseHelper.processedEventCount() == 1
    }

    def "an out-of-order older event never moves last_visit_date backwards"() {
        given:
        def patientId = databaseHelper.insertPatient("Jane", "Doe", "jane@example.com")

        when: "a newer completion arrives first, then an older one"
        publish(event(UUID.randomUUID(), patientId, "2026-08-05T10:00:00Z"))
        await().atMost(15, SECONDS).until {
            databaseHelper.lastVisitDate(patientId) == LocalDate.parse("2026-08-05")
        }
        publish(event(UUID.randomUUID(), patientId, "2026-08-01T10:00:00Z"))
        await().atMost(15, SECONDS).until {
            databaseHelper.processedEventCount() == 2
        }

        then: "both events were consumed, but the date kept the newer value"
        databaseHelper.lastVisitDate(patientId) == LocalDate.parse("2026-08-05")

        and: "nothing was dead-lettered"
        rabbitTemplate.receive(MessagingConstants.DEAD_LETTER_QUEUE) == null
    }

    // --- fixtures ---

    private static String event(UUID eventId, long patientId, String completedAt) {
        JsonOutput.toJson([
                eventId    : eventId.toString(),
                visitId    : 123,
                patientId  : patientId,
                completedAt: completedAt,
        ])
    }

    private void publish(String json) {
        def properties = new MessageProperties(contentType: "application/json")
        rabbitTemplate.send(MessagingConstants.VISIT_EVENTS_EXCHANGE,
                MessagingConstants.VISIT_COMPLETED_ROUTING_KEY,
                new Message(json.bytes, properties))
    }

    private void drainDlq() {
        while (rabbitTemplate.receive(MessagingConstants.DEAD_LETTER_QUEUE) != null) {
            // discard leftovers from previous tests
        }
    }
}
