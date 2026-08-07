package com.clinic.visittracker.messaging;

import com.clinic.visittracker.dao.OutboxEventDao;
import com.clinic.visittracker.entity.OutboxEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

/**
 * Transactional-outbox relay: events are written to {@code outbox_event} in the same
 * transaction as the state change; this scheduler drains unpublished rows and sends
 * them to RabbitMQ. Delivery is at-least-once (a crash between publish and commit
 * re-publishes) — consumers deduplicate by {@code eventId}. {@code FOR UPDATE SKIP LOCKED}
 * keeps concurrent relay runs from double-publishing the same row.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxRelay {

    private final OutboxEventDao outboxEventDao;
    private final RabbitTemplate rabbitTemplate;
    private final TransactionTemplate transactionTemplate;

    @Value("${outbox.relay.batch-size:50}")
    private int batchSize;

    @Scheduled(fixedDelayString = "${outbox.relay.delay-ms:1000}")
    public void relay() {
        try {
            Integer published = transactionTemplate.execute(status -> drainBatch());
            if (published != null && published > 0) {
                log.debug("Outbox relay published {} event(s)", published);
            }
        } catch (RuntimeException e) {
            // transaction rolled back: rows stay unpublished and are retried next tick
            log.warn("Outbox relay run failed, will retry: {}", e.getMessage());
        }
    }

    private int drainBatch() {
        List<OutboxEvent> batch = outboxEventDao.findUnpublishedForUpdateSkipLocked(batchSize);
        for (OutboxEvent event : batch) {
            MessageProperties properties = new MessageProperties();
            properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            properties.setContentEncoding(StandardCharsets.UTF_8.name());
            properties.setMessageId(event.getEventId().toString());
            Message message = new Message(event.getPayload().getBytes(StandardCharsets.UTF_8), properties);
            rabbitTemplate.send(event.getExchange(), event.getRoutingKey(), message);
            outboxEventDao.markPublished(event.getId(), Instant.now());
        }
        return batch.size();
    }
}
