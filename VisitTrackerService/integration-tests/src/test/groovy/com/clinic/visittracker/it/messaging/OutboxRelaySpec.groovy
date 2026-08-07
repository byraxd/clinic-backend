package com.clinic.visittracker.it.messaging

import com.clinic.visittracker.it.BaseSpecification
import org.awaitility.Awaitility
import org.springframework.amqp.core.AmqpAdmin
import org.springframework.amqp.core.Binding
import org.springframework.amqp.core.BindingBuilder
import org.springframework.amqp.core.Queue
import org.springframework.amqp.core.TopicExchange
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.beans.factory.annotation.Autowired

import java.time.Duration

/**
 * Integration spec for the scheduled {@code OutboxRelay} in isolation: rows are
 * inserted straight into {@code outbox_event} (no visit workflow involved) and the
 * relay (200ms poll delay in tests) must publish them to the real broker and mark
 * them published.
 */
class OutboxRelaySpec extends BaseSpecification {

    static final String TEST_QUEUE = 'it.outbox-relay'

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

    def 'an unpublished outbox row is published to RabbitMQ and marked published'() {
        given:
        def eventId = UUID.randomUUID()
        databaseHelper.insertOutboxEvent(eventId, 'visit.events', 'visit.completed', '{"visitId":123}')

        expect: 'the relay drains the row within a few poll cycles'
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted {
            assert databaseHelper.countUnpublishedOutboxEvents() == 0
        }
        databaseHelper.countOutboxEvents() == 1

        and: 'the message arrives on the broker with the stored payload and eventId as messageId'
        def message = Awaitility.await().atMost(Duration.ofSeconds(10))
                .until({ rabbitTemplate.receive(TEST_QUEUE, 200) }, { it != null })
        new String(message.body, 'UTF-8') == '{"visitId":123}'
        message.messageProperties.messageId == eventId.toString()
        message.messageProperties.contentType == 'application/json'

        and: 'the row is published exactly once — no duplicate on later ticks'
        rabbitTemplate.receive(TEST_QUEUE, 500) == null
    }

    def 'the relay drains multiple pending rows in one sweep'() {
        given:
        def ids = (1..3).collect { UUID.randomUUID() }
        ids.eachWithIndex { uuid, i ->
            databaseHelper.insertOutboxEvent(uuid, 'visit.events', 'visit.completed', "{\"visitId\":${i}}".toString())
        }

        expect:
        Awaitility.await().atMost(Duration.ofSeconds(10)).untilAsserted {
            assert databaseHelper.countUnpublishedOutboxEvents() == 0
        }

        and: 'all three messages arrive, in insertion order'
        def messages = (1..3).collect {
            Awaitility.await().atMost(Duration.ofSeconds(10))
                    .until({ rabbitTemplate.receive(TEST_QUEUE, 200) }, { it != null })
        }
        messages*.messageProperties*.messageId == ids*.toString()
        rabbitTemplate.receive(TEST_QUEUE, 500) == null
    }
}
