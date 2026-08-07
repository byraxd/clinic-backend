package com.clinic.visittracker.it.e2e

import com.clinic.visittracker.it.BaseSpecification
import groovy.json.JsonSlurper
import org.awaitility.Awaitility
import org.springframework.amqp.core.AmqpAdmin
import org.springframework.amqp.core.Binding
import org.springframework.amqp.core.BindingBuilder
import org.springframework.amqp.core.Queue
import org.springframework.amqp.core.TopicExchange
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpEntity
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType

import java.time.Duration

/**
 * End-to-end proof of the transactional outbox: completing a visit publishes a
 * {@code visit.completed} event to the real broker, consumed here from a test
 * queue bound to {@code visit.events}/{@code visit.completed}.
 */
class VisitCompletedEventSpec extends BaseSpecification {

    static final String VISITS = '/api/v1/visits'
    static final String TEST_QUEUE = 'it.visit-completed'

    @Autowired
    RabbitTemplate rabbitTemplate

    @Autowired
    AmqpAdmin amqpAdmin

    def setup() {
        // not auto-delete: RabbitTemplate.receive cancels its consumer after each poll,
        // which would delete an auto-delete queue mid-test
        amqpAdmin.declareQueue(new Queue(TEST_QUEUE, false, false, false))
        amqpAdmin.declareBinding(BindingBuilder.bind(new Queue(TEST_QUEUE))
                .to(new TopicExchange('visit.events')).with('visit.completed') as Binding)
        amqpAdmin.purgeQueue(TEST_QUEUE, false)
    }

    def 'completing a visit publishes the visit.completed event with the contract payload'() {
        given:
        stubPatientExists(45L)
        def created = restTemplate.postForEntity(VISITS,
                createVisitBody(45L, '2026-09-01T10:00:00Z', '2026-09-01T10:30:00Z'), Map)
        long visitId = created.body.id as long

        when:
        def response = patchStatus(visitId, 'COMPLETED')

        then:
        response.statusCode.value() == 200

        and: 'the relay drains the outbox row'
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted {
            assert databaseHelper.countOutboxEvents() == 1
            assert databaseHelper.countUnpublishedOutboxEvents() == 0
        }

        and: 'the event arrives on the broker with the exact CONTRACTS.md payload'
        def message = Awaitility.await().atMost(Duration.ofSeconds(10))
                .until({ rabbitTemplate.receive(TEST_QUEUE, 200) }, { it != null })
        message.messageProperties.contentType == 'application/json'
        def payload = new JsonSlurper().parseText(new String(message.body, 'UTF-8'))
        payload.keySet() == ['eventId', 'visitId', 'patientId', 'completedAt'] as Set
        UUID.fromString(payload.eventId as String) != null
        payload.visitId == visitId
        payload.patientId == 45
        payload.completedAt == '2026-09-01T10:30:00Z'

        and: 'no second event is published'
        rabbitTemplate.receive(TEST_QUEUE, 500) == null
    }

    def 'cancelling a visit publishes nothing'() {
        given:
        def id = databaseHelper.insertVisitUtc(45L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00')

        when:
        def response = patchStatus(id, 'CANCELLED')

        then:
        response.statusCode.value() == 200
        databaseHelper.countOutboxEvents() == 0
        rabbitTemplate.receive(TEST_QUEUE, 500) == null
    }

    private patchStatus(long id, String status) {
        def headers = new HttpHeaders(contentType: MediaType.APPLICATION_JSON)
        restTemplate.exchange("$VISITS/$id/status", HttpMethod.PATCH,
                new HttpEntity([status: status], headers), Map)
    }

}
