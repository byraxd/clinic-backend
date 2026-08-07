package com.clinic.patientservice.dao;

import java.util.UUID;

public interface ProcessedEventDao {

    /**
     * Records the event id if it has not been seen before.
     *
     * @return true if this call claimed the event (first delivery), false if it was already processed
     */
    boolean markProcessed(UUID eventId);
}
