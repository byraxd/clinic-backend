package com.clinic.visittracker.it.dao

import com.clinic.visittracker.dao.OutboxEventDao
import com.clinic.visittracker.entity.OutboxEvent
import com.clinic.visittracker.it.BaseSpecification
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate

import java.time.Instant

class OutboxEventDaoSpec extends BaseSpecification {

    @Autowired
    OutboxEventDao outboxEventDao

    @Autowired
    TransactionTemplate transactionTemplate

    def 'unpublished events are found in insertion order and disappear once marked published'() {
        // Everything runs inside one rolled-back transaction: uncommitted rows are
        // invisible to the scheduled outbox relay, so the test cannot race with it.
        expect:
        transactionTemplate.execute { status ->
            def first = outboxEventDao.insert(event('11111111-1111-1111-1111-111111111111'))
            def second = outboxEventDao.insert(event('22222222-2222-2222-2222-222222222222'))

            def unpublished = outboxEventDao.findUnpublishedForUpdateSkipLocked(10)
            assert unpublished*.id == [first.id, second.id]
            assert unpublished[0].payload == '{"visitId":123}'
            assert unpublished[0].exchange == 'visit.events'
            assert unpublished[0].routingKey == 'visit.completed'
            assert unpublished[0].publishedAt == null

            outboxEventDao.markPublished(first.id, Instant.parse('2026-08-06T14:30:00Z'))
            assert outboxEventDao.findUnpublishedForUpdateSkipLocked(10)*.id == [second.id]

            status.setRollbackOnly()
            true
        }
    }

    def 'limit caps the drained batch'() {
        expect:
        transactionTemplate.execute { status ->
            5.times { outboxEventDao.insert(event(UUID.randomUUID().toString())) }
            assert outboxEventDao.findUnpublishedForUpdateSkipLocked(2).size() == 2
            status.setRollbackOnly()
            true
        }
    }

    private static OutboxEvent event(String uuid) {
        OutboxEvent.builder()
                .eventId(UUID.fromString(uuid))
                .exchange('visit.events')
                .routingKey('visit.completed')
                .payload('{"visitId":123}')
                .createdAt(Instant.now())
                .build()
    }
}
