package com.clinic.visittracker.dao;

import com.clinic.visittracker.entity.OutboxEvent;

import java.time.Instant;
import java.util.List;

public interface OutboxEventDao {

    OutboxEvent insert(OutboxEvent event);

    /**
     * Unpublished events, oldest first, locked with {@code FOR UPDATE SKIP LOCKED}
     * so concurrent relay runs never publish the same row twice. Call inside a transaction.
     */
    List<OutboxEvent> findUnpublishedForUpdateSkipLocked(int limit);

    void markPublished(long id, Instant publishedAt);
}
