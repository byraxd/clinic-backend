package com.clinic.visittracker.messaging

import com.clinic.visittracker.dao.OutboxEventDao
import com.clinic.visittracker.entity.OutboxEvent
import org.springframework.amqp.AmqpException
import org.springframework.amqp.core.Message
import org.springframework.amqp.core.MessageProperties
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.transaction.TransactionStatus
import org.springframework.transaction.support.TransactionCallback
import org.springframework.transaction.support.TransactionTemplate
import spock.lang.Specification

import java.time.Instant

class OutboxRelaySpec extends Specification {

    OutboxEventDao outboxEventDao = Mock()
    RabbitTemplate rabbitTemplate = Mock()
    TransactionTemplate transactionTemplate = Stub() {
        // run the drain callback inline, propagating whatever it throws (a real
        // TransactionTemplate rethrows the callback's RuntimeException after rollback)
        execute(_) >> { TransactionCallback callback -> callback.doInTransaction(Stub(TransactionStatus)) }
    }

    OutboxRelay relay = new OutboxRelay(outboxEventDao, rabbitTemplate, transactionTemplate)

    def setup() {
        relay.@batchSize = 50
    }

    def 'publishes each drained event and marks it published'() {
        given:
        def first = event(1L, '11111111-1111-1111-1111-111111111111')
        def second = event(2L, '22222222-2222-2222-2222-222222222222')

        when:
        relay.relay()

        then:
        1 * outboxEventDao.findUnpublishedForUpdateSkipLocked(50) >> [first, second]

        and: 'each event is sent to its exchange/routing key with the JSON payload and eventId as messageId'
        1 * rabbitTemplate.send('visit.events', 'visit.completed', { Message m ->
            new String(m.body, 'UTF-8') == '{"visitId":1}' &&
                    m.messageProperties.messageId == '11111111-1111-1111-1111-111111111111' &&
                    m.messageProperties.contentType == MessageProperties.CONTENT_TYPE_JSON &&
                    m.messageProperties.contentEncoding == 'UTF-8'
        })
        1 * rabbitTemplate.send('visit.events', 'visit.completed', { Message m ->
            new String(m.body, 'UTF-8') == '{"visitId":2}' &&
                    m.messageProperties.messageId == '22222222-2222-2222-2222-222222222222'
        })

        and:
        1 * outboxEventDao.markPublished(1L, _ as Instant)
        1 * outboxEventDao.markPublished(2L, _ as Instant)
        0 * outboxEventDao.markPublished(*_)
    }

    def 'an empty drain publishes nothing'() {
        when:
        relay.relay()

        then:
        1 * outboxEventDao.findUnpublishedForUpdateSkipLocked(50) >> []
        0 * rabbitTemplate.send(*_)
        0 * outboxEventDao.markPublished(*_)
    }

    def 'a publish failure does not mark that event published and is swallowed for retry on the next tick'() {
        given:
        def first = event(1L, '11111111-1111-1111-1111-111111111111')
        def second = event(2L, '22222222-2222-2222-2222-222222222222')
        outboxEventDao.findUnpublishedForUpdateSkipLocked(50) >> [first, second]

        when:
        relay.relay()

        then: 'the first event goes through before the broker starts failing'
        1 * rabbitTemplate.send('visit.events', 'visit.completed',
                { Message m -> new String(m.body, 'UTF-8') == '{"visitId":1}' })
        1 * outboxEventDao.markPublished(1L, _ as Instant)

        and: 'the failing event is never marked published (the whole tx rolls back and retries later)'
        1 * rabbitTemplate.send('visit.events', 'visit.completed',
                { Message m -> new String(m.body, 'UTF-8') == '{"visitId":2}' }) >> {
            throw new AmqpException('broker gone')
        }
        0 * outboxEventDao.markPublished(2L, _)

        and: 'relay() itself never propagates — the scheduler must survive'
        noExceptionThrown()
    }

    private static OutboxEvent event(long id, String eventId) {
        OutboxEvent.builder()
                .id(id)
                .eventId(UUID.fromString(eventId))
                .exchange('visit.events')
                .routingKey('visit.completed')
                .payload("{\"visitId\":${id}}".toString())
                .createdAt(Instant.parse('2026-08-06T14:30:00Z'))
                .build()
    }
}
